/*
 * Copyright © 2015 Integrated Knowledge Management (support@ikm.dev)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package dev.ikm.tinkar.entity.boundary;

import dev.ikm.tinkar.common.id.LongIdCollection;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.FieldDefinitionForEntity;
import dev.ikm.tinkar.entity.PatternEntityVersion;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiom;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpression;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import dev.ikm.tinkar.terms.ConceptFacade;
import dev.ikm.tinkar.terms.PatternFacade;
import org.eclipse.collections.api.set.primitive.MutableLongSet;
import org.eclipse.collections.impl.set.mutable.primitive.LongHashSet;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves a module's {@link Residence} through the taxonomy, with inheritance: a module that is a
 * kind of {@code KernelConcept.SHARED_MODULE} at any depth is shared, one that is a kind of
 * {@code KernelConcept.FILE_MODULE} is local data saved in a file, any other kind of
 * {@code KernelConcept.LOCAL_MODULE} is local, and every other module is ubiquitous
 * (IKE-Network/ike-issues#1313; design {@code design-2026-11-22-knowledge-shared-local}, its kinds
 * made reaches by KEC on 2026-12-07). The File
 * module is a kind of the Local module in the starter set of 2026-11-22; in a store loaded with an
 * older one the two are separate parents, so reaching the File module is enough either way.
 *
 * <p>A module's parents are read from its stated axioms, every concept axiom of its latest version,
 * and from its stated and inferred navigation, the field whose meaning is
 * {@code KernelConcept.RELATIONSHIP_ORIGIN}. The axioms come first because a module minted at run
 * time has no navigation until a classifier runs. Latest means the latest version in time,
 * uncommitted ones included, since a module may be written in the transaction being committed.
 *
 * <p>Resolutions are cached; a module's residence is fixed once data is written under it, which the
 * commit validator enforces, so a cached residence does not go stale for any module that matters.
 */
public final class ModuleResidence {

    /**
     * A module's residence, and whether it reaches both the Shared module and the Local module, which
     * their disjointness forbids.
     *
     * @param residence   the residence: shared, local or saved in a file when it reaches that parent,
     *                    else ubiquitous
     * @param conflicting whether it reaches both the Shared module and the Local module
     */
    public record Resolution(Residence residence, boolean conflicting) {

        /** @return the reach of the data written under the module */
        public Reach reach() {
            return residence.reach();
        }

        /** @return whether the data written under the module is saved in a file */
        public boolean savedInFile() {
            return residence.savedInFile();
        }
    }

    private static final Resolution UBIQUITOUS = new Resolution(Residence.UBIQUITOUS, false);
    private static final ConcurrentHashMap<Long, Resolution> CACHE = new ConcurrentHashMap<>();
    /** The parent each module now being written under itself is about to state. */
    private static final ConcurrentHashMap<Long, Long> STATING = new ConcurrentHashMap<>();
    private static final int MAX_DEPTH = 64;

    private ModuleResidence() {
    }

    /**
     * @return whether the store holds any of the parents; until one does, every module is ubiquitous
     */
    public static boolean parentsPresent() {
        return PrimitiveData.get().hasPublicId(KernelConcept.FILE_MODULE.publicId())
                || PrimitiveData.get().hasPublicId(KernelConcept.LOCAL_MODULE.publicId())
                || PrimitiveData.get().hasPublicId(KernelConcept.SHARED_MODULE.publicId());
    }

    /**
     * Resolves a module's residence.
     *
     * @param moduleNid the module concept's nid
     * @return its residence, and whether it reaches both the Shared module and the Local module
     */
    public static Resolution resolve(long moduleNid) {
        if (moduleNid == 0 || !parentsPresent()) {
            return UBIQUITOUS;                           // not cached: a store may gain the parents later
        }
        Resolution cached = CACHE.get(moduleNid);
        if (cached != null) {
            return cached;
        }
        Resolution resolved = walk(moduleNid);
        if (resolved != UBIQUITOUS || !parents(moduleNid).isEmpty()) {
            // A module with no parent yet is being written, such as a document's own module before
            // its parent is stated: ubiquitous for now, and not remembered, or another thread could read
            // it as ubiquitous once it is saved in a file (IKE-Network/ike-issues#1313).
            CACHE.put(moduleNid, resolved);
        }
        return resolved;
    }

    /**
     * Runs a write that creates a module under itself, as a document's own module is created, with the
     * parent it is about to state known from its first record. A module's residence is read from its stated
     * parent, but its STAMP and its concept are stored before that parent can be, and each record goes to
     * a change set, and into the data-use index, as it is stored. Without this they are taken for
     * ubiquitous data: written to the change sets that are synced, and loaded from them when the store next
     * opens, so a module came back, bare, after its document was dropped (IKE-Network/ike-issues#1313).
     * Once the write ends the residence is read from what the store holds, whether it ended well or not.
     *
     * <p>A write that states another parent for a module the store holds, which moves everything
     * written under it to another residence, runs the same way: while it runs the module's residence is
     * the new parent's alone, so what it writes goes where the rest is going.
     *
     * @param module the module's concept
     * @param parent the parent the write states, such as {@code KernelConcept.FILE_MODULE}
     * @param write  the write: the module's concept, its stated parent, and anything else of the module's own
     */
    public static void writeModule(ConceptFacade module, ConceptFacade parent, Runnable write) {
        long nid = EntityService.get().nidForConcept(module.publicId());
        STATING.put(nid, parent.nid());
        CACHE.remove(nid);
        EntityBoundaries.clear();                        // what is written under the module takes its residence
        try {
            write.run();
        } finally {
            STATING.remove(nid);
            CACHE.remove(nid);
            EntityBoundaries.clear();
        }
    }

    /** Forgets every resolution, for a store that was reopened or a test that rewrites modules. */
    public static void clear() {
        CACHE.clear();
    }

    private static Resolution walk(long moduleNid) {
        long file = present(KernelConcept.FILE_MODULE.publicId()) ? KernelConcept.FILE_MODULE.nid() : Long.MIN_VALUE;
        long local = present(KernelConcept.LOCAL_MODULE.publicId()) ? KernelConcept.LOCAL_MODULE.nid() : Long.MIN_VALUE;
        long shared = present(KernelConcept.SHARED_MODULE.publicId()) ? KernelConcept.SHARED_MODULE.nid() : Long.MIN_VALUE;
        if (file == Long.MIN_VALUE && local == Long.MIN_VALUE && shared == Long.MIN_VALUE) {
            return UBIQUITOUS;
        }
        boolean reachedFile = false;
        Set<Reach> reached = EnumSet.noneOf(Reach.class);
        MutableLongSet seen = new LongHashSet();
        Deque<long[]> work = new ArrayDeque<>();
        work.push(new long[] {moduleNid, 0});
        while (!work.isEmpty()) {
            long[] at = work.pop();
            long nid = at[0];
            if (!seen.add(nid) || at[1] > MAX_DEPTH) {
                continue;
            }
            if (nid == file) {
                reachedFile = true;                      // a kind of the Local module, so the walk stops here
                reached.add(Reach.LOCAL);
                continue;
            }
            if (nid == local) {
                reached.add(Reach.LOCAL);
                continue;
            }
            if (nid == shared) {
                reached.add(Reach.SHARED);
                continue;
            }
            parents(nid).forEach(parent -> work.push(new long[] {parent, at[1] + 1}));
        }
        if (reached.contains(Reach.SHARED) && reached.contains(Reach.LOCAL)) {
            return new Resolution(Residence.LOCAL, true);
        }
        if (reachedFile) {
            return new Resolution(Residence.SAVED_IN_FILE, false);  // also a kind of the Local module, by another route
        }
        return reached.isEmpty() ? UBIQUITOUS : new Resolution(Residence.of(reached.iterator().next()), false);
    }

    private static boolean present(dev.ikm.tinkar.common.id.PublicId id) {
        return PrimitiveData.get().hasPublicId(id);
    }

    /**
     * A concept's parents: the concept axioms of its stated axioms and its navigation origins, or the
     * parent it is about to state while it is being written ({@link #writeModule}).
     */
    static MutableLongSet parents(long conceptNid) {
        MutableLongSet parents = new LongHashSet();
        Long stating = STATING.get(conceptNid);
        if (stating != null) {
            parents.add(stating);
            return parents;                              // not what it states now, when it is moving to another residence
        }
        EntityService.get().semanticsForComponentOfPattern(conceptNid, KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN.nid())
                .forEach(semantic -> {
                    SemanticEntityVersion latest = latest(semantic);
                    if (latest != null && !latest.fieldValues().isEmpty() && latest.fieldValues().get(0) instanceof DiTreeEntity tree) {
                        for (LogicalAxiom.Atom.ConceptAxiom axiom : new LogicalExpression(tree).nodesOfType(LogicalAxiom.Atom.ConceptAxiom.class)) {
                            parents.add(axiom.concept().nid());
                        }
                    }
                });
        navigationParents(conceptNid, KernelPattern.STATED_NAVIGATION_PATTERN, parents);
        navigationParents(conceptNid, KernelPattern.INFERRED_NAVIGATION_PATTERN, parents);
        parents.remove(conceptNid);
        return parents;
    }

    private static void navigationParents(long conceptNid, PatternFacade pattern, MutableLongSet into) {
        if (!present(pattern.publicId())) {
            return;
        }
        int origin = originField(pattern.nid());
        if (origin < 0) {
            return;
        }
        EntityService.get().semanticsForComponentOfPattern(conceptNid, pattern.nid()).forEach(semantic -> {
            SemanticEntityVersion latest = latest(semantic);
            if (latest != null && latest.fieldValues().size() > origin && latest.fieldValues().get(origin) instanceof LongIdCollection ids) {
                into.addAll(ids.toArray());
            }
        });
    }

    private static int originField(long patternNid) {
        PatternEntityVersion version = EntityBoundaries.latestPattern(patternNid);
        if (version == null) {
            return -1;
        }
        long origin = KernelConcept.RELATIONSHIP_ORIGIN.nid();
        int index = 0;
        for (FieldDefinitionForEntity definition : version.fieldDefinitions()) {
            if (definition.meaningNid() == origin) {
                return index;
            }
            index++;
        }
        return -1;
    }

    /**
     * The latest version in time, uncommitted included, cancelled excluded. A version whose STAMP
     * the store does not hold yet is left out: a load writes records in parallel, so a version can
     * be stored before its STAMP, and its state and time are unknown until then. The load phase's
     * end resolves every module again ({@code DataUseIndex}).
     */
    static SemanticEntityVersion latest(SemanticEntity<? extends SemanticEntityVersion> semantic) {
        SemanticEntityVersion latest = null;
        for (SemanticEntityVersion version : semantic.versions()) {
            if (version.stamp() == null || version.canceled()) {
                continue;
            }
            if (latest == null || version.time() >= latest.time()) {
                latest = version;
            }
        }
        return latest;
    }
}
