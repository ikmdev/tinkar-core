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

import dev.ikm.tinkar.entity.Entity;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityVersion;
import dev.ikm.tinkar.entity.PatternEntity;
import dev.ikm.tinkar.entity.PatternEntityVersion;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.StampEntity;
import dev.ikm.tinkar.entity.StampEntityVersion;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The {@link Residence} of components, and so their {@link Reach} (IKE-Network/ike-issues#1313). A
 * component's residence is its <em>birth residence</em>: the residence of the module its first version
 * was written under. A pattern's residence bounds its elements: every element of a shared or local
 * pattern resides where the pattern does, while a ubiquitous pattern may hold elements of any residence,
 * such as the names of a local pattern, each residing where its own first version does.
 */
public final class EntityBoundaries {

    private static final ConcurrentHashMap<Long, Residence> BIRTH = new ConcurrentHashMap<>();
    private static final int CACHE_LIMIT = 500_000;

    private EntityBoundaries() {
    }

    /** Forgets every cached birth residence. */
    public static void clear() {
        BIRTH.clear();
    }

    /**
     * The residence of the module a STAMP names.
     *
     * @param stampNid the STAMP's nid
     * @return the module's resolution, ubiquitous when the STAMP cannot be read
     */
    public static ModuleResidence.Resolution stampResidence(long stampNid) {
        return ModuleResidence.resolve(moduleOf(stampNid));
    }

    /**
     * The module a STAMP names: its latest version's module.
     *
     * @param stampNid the STAMP's nid
     * @return the module's nid, {@code 0} when the STAMP cannot be read
     */
    public static long moduleOf(long stampNid) {
        Optional<? extends Entity<? extends EntityVersion>> stamp = read(stampNid);
        if (stamp.isPresent() && stamp.get() instanceof StampEntity<?> s) {
            StampEntityVersion last = null;
            for (EntityVersion version : s.versions()) {
                if (version instanceof StampEntityVersion sv && (last == null || sv.time() >= last.time())) {
                    last = sv;
                }
            }
            return last == null ? 0 : last.moduleNid();
        }
        return 0;
    }

    /**
     * A component's birth residence: the residence of the module of its first version in time. A
     * component every version of which is uncommitted is born in the transaction being committed.
     *
     * @param nid the component's nid
     * @return its residence, ubiquitous when it cannot be read
     */
    public static Residence birthResidence(long nid) {
        Residence cached = BIRTH.get(nid);
        if (cached != null) {
            return cached;
        }
        Optional<? extends Entity<? extends EntityVersion>> held = read(nid);
        if (held.isEmpty()) {
            return Residence.UBIQUITOUS;
        }
        if (held.get() instanceof StampEntity<?>) {
            // A STAMP resides where the module it names does: a git document's commit is saved in a file,
            // so ubiquitous data commenting on it refers to data saved in a file (IKE-Network/ike-issues#1355).
            return stampResidence(nid).residence();
        }
        EntityVersion first = null;
        for (EntityVersion version : held.get().versions()) {
            if (version.canceled()) {
                continue;
            }
            if (first == null || version.time() < first.time()) {
                first = version;
            }
        }
        if (first == null) {
            return Residence.UBIQUITOUS;
        }
        Residence residence = stampResidence(first.stampNid()).residence();
        if (first.time() != Long.MAX_VALUE) {          // a committed birth never changes
            if (BIRTH.size() > CACHE_LIMIT) {
                BIRTH.clear();
            }
            BIRTH.put(nid, residence);
        }
        return residence;
    }

    /**
     * Where a reference to a component leads: the component's birth residence, or its pattern's when
     * that pattern is shared or local.
     *
     * @param nid the referenced component's nid
     * @return its residence
     */
    public static Residence residenceOf(long nid) {
        java.util.OptionalLong keyedUnder = patternFromNid(nid);
        if (keyedUnder.isPresent()) {
            // The layout carries the pattern in the nid: its residence, cached by the pattern's nid,
            // answers without reading the element (IKE-Network/ike-issues#1313).
            Residence pattern = birthResidence(keyedUnder.getAsLong());
            return pattern.reach() != Reach.UBIQUITOUS ? pattern : birthResidence(nid);
        }
        Optional<? extends Entity<? extends EntityVersion>> held = read(nid);
        if (held.isPresent() && held.get() instanceof SemanticEntity<?> semantic) {
            Residence pattern = birthResidence(semantic.patternNid());
            if (pattern.reach() != Reach.UBIQUITOUS) {
                return pattern;                          // a shared or local pattern's elements all reside where it does
            }
        }
        return birthResidence(nid);
    }

    /**
     * How far a component travels: the reach of its {@linkplain #residenceOf residence}.
     *
     * @param nid the component's nid
     * @return its reach
     */
    public static Reach reachOf(long nid) {
        return residenceOf(nid).reach();
    }

    /**
     * Whether a component is local data saved in a file outside the knowledge base, so that Komet's copy
     * of it is read from the file and dropped when the knowledge base next opens.
     *
     * @param nid the component's nid
     * @return whether its {@linkplain #residenceOf residence} is saved in a file
     */
    public static boolean savedInFile(long nid) {
        return residenceOf(nid).savedInFile();
    }

    /**
     * The nid of the pattern a component is keyed under, from its nid alone where the layout
     * carries the pattern: the 6-bit, 8-bit and 64-bit layouts. Empty in a sequential store, whose
     * nids carry no pattern, and for a pattern itself, keyed under the pattern-of-patterns.
     *
     * @param nid the component's nid
     * @return its pattern's nid, if the nid says
     */
    static java.util.OptionalLong patternFromNid(long nid) {
        dev.ikm.tinkar.common.id.impl.NidLayout layout = dev.ikm.tinkar.common.id.impl.NidLayout.active();
        if (layout == dev.ikm.tinkar.common.id.impl.NidLayout.SEQUENTIAL) {
            return java.util.OptionalLong.empty();
        }
        int patternOfPatterns = layout.patternPatternSequence();
        int sequence;
        try {
            sequence = layout.decodePatternSequence(nid);
            if (sequence <= 0 || sequence == patternOfPatterns) {
                return java.util.OptionalLong.empty();
            }
            return java.util.OptionalLong.of(layout.encode(patternOfPatterns, sequence));
        } catch (RuntimeException notANidOfTheLayout) {
            return java.util.OptionalLong.empty();
        }
    }

    /** The latest version of a pattern, uncommitted included, or {@code null}. */
    static PatternEntityVersion latestPattern(long patternNid) {
        Optional<? extends Entity<? extends EntityVersion>> held = read(patternNid);
        if (held.isEmpty() || !(held.get() instanceof PatternEntity<?> pattern)) {
            return null;
        }
        PatternEntityVersion latest = null;
        for (EntityVersion version : pattern.versions()) {
            if (version instanceof PatternEntityVersion pv && !pv.canceled() && (latest == null || pv.time() >= latest.time())) {
                latest = pv;
            }
        }
        return latest;
    }

    static Optional<? extends Entity<? extends EntityVersion>> read(long nid) {
        try {
            return EntityHandle.get(nid).entity();
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }
}
