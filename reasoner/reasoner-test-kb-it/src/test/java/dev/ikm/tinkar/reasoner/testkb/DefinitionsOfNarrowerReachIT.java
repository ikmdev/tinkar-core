/*
 * Copyright © 2026 IKE Network (support@ike.network)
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
package dev.ikm.tinkar.reasoner.testkb;

import dev.ikm.tinkar.common.id.LongIdSet;
import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.service.CachingService;
import dev.ikm.tinkar.common.service.PluggableService;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.service.ServiceKeys;
import dev.ikm.tinkar.common.service.ServiceProperties;
import dev.ikm.tinkar.common.service.TrackingCallable;
import dev.ikm.tinkar.common.util.uuid.UuidT5Generator;
import dev.ikm.tinkar.coordinate.Calculators;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculator;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculatorWithCache;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.boundary.CommitBoundary;
import dev.ikm.tinkar.entity.boundary.EntityBoundaries;
import dev.ikm.tinkar.entity.boundary.ModuleResidence;
import dev.ikm.tinkar.entity.boundary.Residence;
import dev.ikm.tinkar.entity.builder.ActiveStamp;
import dev.ikm.tinkar.entity.builder.InactiveStamp;
import dev.ikm.tinkar.entity.builder.Stamp;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiom;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpressionBuilder;
import dev.ikm.tinkar.entity.load.LoadEntitiesFromProtobufFile;
import dev.ikm.tinkar.entity.transaction.StampedWriter;
import dev.ikm.tinkar.importer.StoreWriter;
import dev.ikm.tinkar.reasoner.service.ClassifierResults;
import dev.ikm.tinkar.reasoner.service.ReasonerService;
import dev.ikm.tinkar.terms.ConceptFacade;
import dev.ikm.tinkar.terms.EntityProxy;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import dev.ikm.tinkar.terms.PatternFacade;
import dev.ikm.tinkar.terms.State;
import org.eclipse.collections.api.set.primitive.ImmutableLongSet;
import org.eclipse.collections.impl.factory.primitive.LongSets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The reasoner reads only a stated definition that is ubiquitous data (KEC, 2026-12-18;
 * IKE-Network/ike-issues#1313). Its results are ubiquitous data, which every copy of the knowledge
 * base holds, so they may refer to no shared or local concept, and no shared or local definition may
 * change them.
 *
 * <p>The definitions of narrower reach a knowledge base holds today are those of documents' own
 * modules: every document has a module of its own, written under itself with a stated definition
 * that makes it a kind of the Local module (a document kept only in this knowledge base), of the
 * File module (a document saved in a file) or of the Shared module. Until 2026-12-18 the reasoner
 * read that definition and wrote the module's results under the view's module, and the commit
 * boundary refused the whole write, so a knowledge base with one such document took no reasoner run
 * (found 2026-12-17, on a knowledge base with three documents made by Copy into This Knowledge
 * Base).
 *
 * <p>The tests share one store and run in order: the incremental run comes first, while the store
 * holds no definition of narrower reach, so that it alone meets one.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DefinitionsOfNarrowerReachIT {

    private static final UUID NAMESPACE = UUID.fromString("7d0f4c52-92b1-5a0e-8c0b-3f1c5a7e9b24");

    @BeforeAll
    void loadStarterSet() throws Exception {
        CachingService.clearAll();
        ModuleResidence.clear();
        EntityBoundaries.clear();
        ServiceProperties.set(ServiceKeys.DATA_STORE_ROOT,
                Files.createDirectories(Path.of("target", "stores", getClass().getSimpleName())).toFile());
        PrimitiveData.selectControllerByName("Load Memory-Only 64-bit Store");
        PrimitiveData.start();
        new LoadEntitiesFromProtobufFile(Path.of("target", "data", "ike-starter-set-unreasoned-pb.zip").toFile())
                .compute();
    }

    @AfterAll
    void stop() {
        ModuleResidence.clear();
        EntityBoundaries.clear();
        PrimitiveData.stop();
    }

    /**
     * Komet hands an incremental run every stated definition changed since the last run, and making
     * a document writes its module's. The run passes over it and takes the others.
     */
    @Test
    @Order(1)
    void anIncrementalRunPassesOverTheDefinitionOfADocumentsModule() throws Exception {
        assertChecked();
        PublicId before = id("before the edits");
        writeUnderRoot(before);
        ReasonerService reasoner = classified();
        reasoner.writeInferredResults();

        PublicId edited = id("edited since");
        writeUnderRoot(edited);
        ConceptFacade module = EntityProxy.Concept.make("A document made since the last run", id("document made since"));
        writeOwnModule(module, KernelConcept.LOCAL_MODULE);
        assertEquals(Residence.LOCAL, EntityBoundaries.residenceOf(nid(module.publicId())));

        reasoner.processIncremental(List.of(),
                List.of(statedDefinition(module.publicId()), statedDefinition(edited)), quiet());
        reasoner.buildNecessaryNormalForm();
        assertFalse(reasoner.getReasonerConceptSet().contains(nid(module.publicId())),
                "the module, local data, is not part of the reasoner concept set");
        assertTrue(reasoner.getReasonerConceptSet().contains(nid(edited)), "the ubiquitous edit is taken");
        ClassifierResults results = reasoner.writeInferredResults();

        ViewCalculator after = ViewCalculatorWithCache.getCalculator(results.getViewCoordinate());
        assertEquals(LongSets.immutable.of(KernelConcept.ROOT_VERTEX.nid()), parents(after, edited).orElseThrow(),
                "the edited concept's result is written");
        assertNoInferredForm(module.publicId());
    }

    /** The fault of 2026-12-17: a document made by Copy into This Knowledge Base. */
    @Test
    @Order(2)
    void aFullRunWritesItsResultsBesideADocumentKeptHere() throws Exception {
        runBeside("kept here", KernelConcept.LOCAL_MODULE, Residence.LOCAL);
    }

    /** A document opened from a file since the knowledge base opened. */
    @Test
    @Order(3)
    void aFullRunWritesItsResultsBesideADocumentSavedInAFile() throws Exception {
        runBeside("saved in a file", KernelConcept.FILE_MODULE, Residence.SAVED_IN_FILE);
    }

    /** A shared document. */
    @Test
    @Order(4)
    void aFullRunWritesItsResultsBesideASharedDocument() throws Exception {
        runBeside("shared", KernelConcept.SHARED_MODULE, Residence.SHARED);
    }

    /**
     * A local stated definition of a ubiquitous concept changes no result. Thing is a kind of First by
     * its ubiquitous definition and a kind of Second by a local one. Retired thing was a kind of First
     * until that definition was retired, is a kind of Second by a local one, and is still named by
     * another concept, so the reasoner looks for its last active definition.
     */
    @Test
    @Order(5)
    void aLocalDefinitionOfAUbiquitousConceptIsNotRead() throws Exception {
        assertChecked();
        PublicId first = id("First"), second = id("Second"), thing = id("Thing"),
                retiredThing = id("Retired thing"), namesIt = id("Names the retired thing");
        long now = System.currentTimeMillis();
        Stamp defined = new ActiveStamp(now - 2_000, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
        Stamp retired = new InactiveStamp(now - 1_000, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
        StoreWriter writer = new StoreWriter(Calculators.Stamp.DevelopmentLatest());
        EntityService.get().beginLoadPhase();
        try {
            for (PublicId concept : new PublicId[] {first, second, thing, retiredThing, namesIt}) {
                writer.concept(defined, concept);
            }
            writer.statedParent(defined, first, KernelConcept.ROOT_VERTEX.publicId());
            writer.statedParent(defined, second, KernelConcept.ROOT_VERTEX.publicId());
        } finally {
            EntityService.get().endLoadPhase();
        }
        // The local definitions, written under the module of a document kept here.
        ConceptFacade module = EntityProxy.Concept.make("Notes kept here", id("notes kept here"));
        writeOwnModule(module, KernelConcept.LOCAL_MODULE);
        writeLocalDefinition(module, thing, second);
        writeLocalDefinition(module, retiredThing, second);
        // The ubiquitous definitions.
        EntityService.get().beginLoadPhase();
        try {
            writer.statedParent(defined, thing, first);
            writer.statedParent(defined, retiredThing, first);
            writer.statedParent(retired, retiredThing, first);
            writer.statedParent(defined, namesIt, retiredThing);
        } finally {
            EntityService.get().endLoadPhase();
        }
        assertEquals(2, EntityService.get().semanticsForComponentOfPattern(nid(thing),
                KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN.nid()).count(), "Thing has both definitions");

        ReasonerService reasoner = classified();
        assertEquals(LongSets.immutable.of(nid(first)), reasoner.getParents(nid(thing)),
                "Thing, by its ubiquitous definition alone");
        assertEquals(LongSets.immutable.of(nid(first)), reasoner.getParents(nid(retiredThing)),
                "Retired thing, by its last active ubiquitous definition");
        assertEquals(LongSets.immutable.of(nid(retiredThing)), reasoner.getParents(nid(namesIt)));
        assertFalse(reasoner.getChildren(nid(second)).contains(nid(thing)));
        assertFalse(reasoner.getChildren(nid(second)).contains(nid(retiredThing)));

        ClassifierResults results = reasoner.writeInferredResults();
        ViewCalculator after = ViewCalculatorWithCache.getCalculator(results.getViewCoordinate());
        assertEquals(LongSets.immutable.of(nid(first)), parents(after, thing).orElseThrow(),
                "and so it is written");
    }

    /**
     * A full run in a store that holds a document's own module, a kind of the parent, beside an
     * ordinary concept: the run's results are written, and none is written for the module.
     */
    private void runBeside(String name, ConceptFacade parent, Residence residence) throws Exception {
        assertChecked();
        PublicId ordinary = id("ordinary beside " + name);
        writeUnderRoot(ordinary);
        ConceptFacade module = EntityProxy.Concept.make("A document " + name, id("document " + name));
        writeOwnModule(module, parent);
        long moduleNid = nid(module.publicId());
        assertEquals(residence, EntityBoundaries.residenceOf(moduleNid), "the module resides where its parent says");

        ReasonerService reasoner = classified();
        assertFalse(reasoner.getReasonerConceptSet().contains(moduleNid),
                "the module is not part of the reasoner concept set");
        ClassifierResults results = reasoner.writeInferredResults();   // refused until 2026-12-18

        ViewCalculator after = ViewCalculatorWithCache.getCalculator(results.getViewCoordinate());
        assertEquals(LongSets.immutable.of(KernelConcept.ROOT_VERTEX.nid()), parents(after, ordinary).orElseThrow(),
                "the ordinary concept's result is written");
        assertTrue(children(after, KernelConcept.ROOT_VERTEX.publicId()).orElseThrow().contains(nid(ordinary)));
        assertNoInferredForm(module.publicId());
        // What every copy holds refers to nothing a copy may lack.
        assertFalse(children(after, parent.publicId()).orElse(LongSets.immutable.empty()).contains(moduleNid),
                "the parent's inferred children, ubiquitous data, do not name the module");
        assertEquals(residence, EntityBoundaries.residenceOf(moduleNid),
                "the module's residence, read from its stated definition, is as it was");
    }

    /** Commits are checked against the data boundary here, and one that crosses it is refused. */
    private static void assertChecked() {
        assertTrue(CommitBoundary.active(), "the starter set holds the module parents, so commits are checked");
        assertEquals(CommitBoundary.Mode.FAIL, CommitBoundary.mode());
    }

    /** No inferred definition and no inferred navigation is written for the concept. */
    private static void assertNoInferredForm(PublicId concept) {
        for (PatternFacade pattern : new PatternFacade[] {KernelPattern.EL_PLUS_PLUS_INFERRED_AXIOMS_PATTERN,
                KernelPattern.INFERRED_NAVIGATION_PATTERN}) {
            assertEquals(0, EntityService.get().semanticsForComponentOfPattern(nid(concept), pattern.nid()).count(),
                    "no semantic of " + pattern.description() + " for a concept that is not ubiquitous data");
        }
    }

    /** A full run under the default view, up to the necessary normal form; nothing is written yet. */
    private static ReasonerService classified() throws Exception {
        ReasonerService reasoner = PluggableService.load(ReasonerService.class).stream().findFirst().orElseThrow().get();
        reasoner.init(Calculators.View.Default(), KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN,
                KernelPattern.EL_PLUS_PLUS_INFERRED_AXIOMS_PATTERN);
        reasoner.extractData(quiet());
        reasoner.loadData(quiet());
        reasoner.computeInferences();
        reasoner.buildNecessaryNormalForm();
        return reasoner;
    }

    /** Writes an ordinary concept, ubiquitous data, stated to be a kind of the root. */
    private static void writeUnderRoot(PublicId concept) {
        Stamp stamp = new ActiveStamp(System.currentTimeMillis(), KernelConcept.USER,
                KernelConcept.SOLOR_OVERLAY_MODULE, KernelConcept.DEVELOPMENT_PATH);
        StoreWriter writer = new StoreWriter(Calculators.Stamp.DevelopmentLatest());
        EntityService.get().beginLoadPhase();
        try {
            writer.concept(stamp, concept);
            writer.statedParent(stamp, concept, KernelConcept.ROOT_VERTEX.publicId());
        } finally {
            EntityService.get().endLoadPhase();
        }
    }

    /**
     * Writes a document's own module as the stamped document plugin does
     * ({@code GitStampVocabulary.seedOwnModule}): its concept, its name and its stated definition, a
     * kind of the parent, all under the module itself.
     */
    private static void writeOwnModule(ConceptFacade module, ConceptFacade parent) {
        ModuleResidence.writeModule(module, parent, () -> {
            try (StampedWriter writer = StampedWriter.open("git-stamp-vocabulary-module", State.ACTIVE,
                    System.currentTimeMillis(), KernelConcept.USER, module, KernelConcept.DEVELOPMENT_PATH)) {
                writer.concept(module.publicId());
                writer.fullyQualifiedName(module.publicId(), module.description());
                writer.semantic(PublicIds.of(UuidT5Generator.get(module.publicId().asUuidArray()[0], "stated axioms")),
                        KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN.publicId(), module.publicId(),
                        kindOf(parent));
                writer.commit();
            }
        });
    }

    /** Writes, under a local module, a second stated definition of a concept: a kind of the parent. */
    private static void writeLocalDefinition(ConceptFacade module, PublicId concept, PublicId parent) {
        try (StampedWriter writer = StampedWriter.open("local stated definition", State.ACTIVE,
                System.currentTimeMillis(), KernelConcept.USER, module, KernelConcept.DEVELOPMENT_PATH)) {
            writer.semantic(PublicIds.of(UuidT5Generator.get(concept.asUuidArray()[0], "stated axioms kept here")),
                    KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN.publicId(), concept,
                    kindOf(EntityProxy.Concept.make(parent)));
            writer.commit();
        }
    }

    /** A stated definition with one necessary set: a kind of the parent. */
    private static DiTreeEntity kindOf(ConceptFacade parent) {
        LogicalExpressionBuilder leb = new LogicalExpressionBuilder();
        leb.NecessarySet(leb.And(new LogicalAxiom.Atom[] {leb.ConceptAxiom(parent)}));
        return (DiTreeEntity) leb.build().sourceGraph();
    }

    /** The concept's one stated definition, as the default view reads it. */
    private static SemanticEntityVersion statedDefinition(PublicId concept) {
        long semanticNid = EntityService.get().semanticsForComponentOfPattern(nid(concept),
                KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN.nid()).mapToLong(SemanticEntity::nid).findFirst()
                .orElseThrow();
        Latest<SemanticEntityVersion> latest = Calculators.View.Default().latest(semanticNid);
        return latest.get();
    }

    private static Optional<ImmutableLongSet> children(ViewCalculator view, PublicId concept) {
        return navigation(view, concept, 0);
    }

    private static Optional<ImmutableLongSet> parents(ViewCalculator view, PublicId concept) {
        return navigation(view, concept, 1);
    }

    /** A field of the concept's inferred navigation as the view reads it; empty when it has none. */
    private static Optional<ImmutableLongSet> navigation(ViewCalculator view, PublicId concept, int field) {
        UUID semanticUuid = UuidT5Generator.singleSemanticUuid(KernelPattern.INFERRED_NAVIGATION_PATTERN.publicId(), concept);
        if (!PrimitiveData.get().hasPublicId(PublicIds.of(semanticUuid))) {
            return Optional.empty();
        }
        SemanticEntity<SemanticEntityVersion> semantic = EntityHandle.get(PublicIds.of(semanticUuid)).asSemantic()
                .map(found -> (SemanticEntity<SemanticEntityVersion>) found).orElse(null);
        if (semantic == null) {
            return Optional.empty();
        }
        Latest<SemanticEntityVersion> latest = view.latest(semantic);
        if (latest.isAbsent()) {
            return Optional.empty();
        }
        return Optional.of(LongSets.immutable.of(((LongIdSet) latest.get().fieldValues().get(field)).toArray()));
    }

    private static PublicId id(String name) {
        return PublicIds.of(UuidT5Generator.get(NAMESPACE, name));
    }

    private static long nid(PublicId concept) {
        return EntityService.get().nidForPublicId(concept);
    }

    private static TrackingCallable<Object> quiet() {
        return new TrackingCallable<>() {
            @Override
            protected Object compute() {
                return null;
            }
        };
    }
}
