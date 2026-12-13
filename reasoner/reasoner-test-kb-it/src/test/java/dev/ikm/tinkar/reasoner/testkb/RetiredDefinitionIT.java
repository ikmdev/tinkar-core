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
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.builder.ActiveStamp;
import dev.ikm.tinkar.entity.builder.InactiveStamp;
import dev.ikm.tinkar.entity.builder.Stamp;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiom;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpressionBuilder;
import dev.ikm.tinkar.importer.StoreWriter;
import dev.ikm.tinkar.reasoner.service.ReasonerService;
import dev.ikm.tinkar.terms.EntityProxy;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.impl.factory.primitive.LongSets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A concept a definition names, whose own definition is retired, is reasoned with the definition
 * it last had, as a layer built on an earlier edition meant it; one with no definition in any
 * version is primitive directly under the root. Either way it, and every concept whose definition
 * names it, gets a necessary normal form. A retired definition that nothing names is not read.
 *
 * <p>The reasoner reasons each definition as it is stated, and never changes one (KEC, 2026-12-12:
 * "The reasoner just reasons according to a stated definition provided. It does not ever modify
 * that definition"). It does not ask whether the concept itself is retired. So a retired concept
 * with an active sufficient set still has every concept that meets the set under it. Keeping active
 * concepts out from under a retired one is the retirement's work: it makes the concept's stated
 * definition primitive, and moves the active concepts that name it.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RetiredDefinitionIT {

    private static final UUID NAMESPACE = UUID.fromString("5b2f0c8e-0d43-5c1e-b7a4-3e6f9d1c2a70");

    @BeforeAll
    void loadStarterSet() throws Exception {
        CachingService.clearAll();
        ServiceProperties.set(ServiceKeys.DATA_STORE_ROOT,
                Files.createDirectories(Path.of("target", "stores", getClass().getSimpleName())).toFile());
        PrimitiveData.selectControllerByName("Load Memory-Only 64-bit Store");
        PrimitiveData.start();
        new dev.ikm.tinkar.entity.load.LoadEntitiesFromProtobufFile(
                Path.of("target", "data", "ike-starter-set-unreasoned-pb.zip").toFile()).compute();
    }

    @AfterAll
    void stop() {
        PrimitiveData.stop();
    }

    @Test
    void retiredAndUndefinedConceptsAreReasonedAndNamedOnes() throws Exception {
        PublicId p = id("P"), a = id("A"), b = id("B"), c = id("C"), d = id("D"), e = id("E");
        long now = System.currentTimeMillis();
        Stamp defined = new ActiveStamp(now - 2_000, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
        Stamp retired = new InactiveStamp(now - 1_000, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
        StoreWriter writer = new StoreWriter(Calculators.Stamp.DevelopmentLatest());
        EntityService.get().beginLoadPhase();
        try {
            for (PublicId concept : new PublicId[] {p, a, b, c, d, e}) {
                writer.concept(defined, concept);
            }
            writer.statedParent(defined, p, KernelConcept.ROOT_VERTEX.publicId());
            // A was a kind of P, until its definition was retired; B, still active, is a kind of A.
            writer.statedParent(defined, a, p);
            writer.statedParent(retired, a, p);
            writer.statedParent(defined, b, a);
            // C has never had a definition; D is a kind of C.
            writer.statedParent(defined, d, c);
            // E was a kind of A, until its definition was retired; nothing names E.
            writer.statedParent(defined, e, a);
            writer.statedParent(retired, e, a);
        } finally {
            EntityService.get().endLoadPhase();
        }

        ReasonerService reasoner = PluggableService.load(ReasonerService.class).stream().findFirst().orElseThrow().get();
        reasoner.init(Calculators.View.Default(), KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN,
                KernelPattern.EL_PLUS_PLUS_INFERRED_AXIOMS_PATTERN);
        reasoner.extractData(quiet());
        reasoner.loadData(quiet());
        reasoner.computeInferences();
        reasoner.buildNecessaryNormalForm();

        assertEquals(LongSets.immutable.of(nid(p)), reasoner.getParents(nid(a)), "A, by its last active definition");
        assertEquals(LongSets.immutable.of(nid(a)), reasoner.getParents(nid(b)));
        assertEquals(LongSets.immutable.of(KernelConcept.ROOT_VERTEX.nid()), reasoner.getParents(nid(c)),
                "C, with no definition, under the root");
        assertEquals(LongSets.immutable.of(nid(c)), reasoner.getParents(nid(d)));
        assertEquals(LongSets.immutable.of(nid(b)), reasoner.getChildren(nid(a)),
                "E, named by nothing, is not under A: its retired definition is not read");
        for (PublicId concept : new PublicId[] {a, b, c, d}) {
            assertNotNull(reasoner.getNecessaryNormalForm(nid(concept)), "a necessary normal form for " + concept);
        }
    }

    @Test
    void retiredConceptWithAnActiveDefinitionIsReasonedByItAsStated() throws Exception {
        PublicId q = id("Q"), r = id("R"), x = id("X"), y = id("Y"), z = id("Z");
        long now = System.currentTimeMillis();
        Stamp defined = new ActiveStamp(now - 2_000, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
        Stamp retired = new InactiveStamp(now - 1_000, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
        StoreWriter writer = new StoreWriter(Calculators.Stamp.DevelopmentLatest());
        EntityService.get().beginLoadPhase();
        try {
            for (PublicId concept : new PublicId[] {q, r, x, y, z}) {
                writer.concept(defined, concept);
            }
            writer.statedParent(defined, q, KernelConcept.ROOT_VERTEX.publicId());
            writer.statedParent(defined, r, KernelConcept.ROOT_VERTEX.publicId());
            // X is defined as exactly a Q that is an R. X itself is retired; its definition is not.
            sufficient(writer, defined, x, q, r);
            writer.concept(retired, x);
            // Y, primitive, is a Q and an R; Z, active, is defined as X was.
            writer.statedParents(defined, y, List.of(q, r));
            sufficient(writer, defined, z, q, r);
        } finally {
            EntityService.get().endLoadPhase();
        }
        assertFalse(Calculators.View.Default().latest(nid(x)).get().active(), "X is retired");
        ReasonerService reasoner = classified();
        assertTrue(reasoner.getEquivalent(nid(z)).contains(nid(x)), "X, still defined as Z is, is equivalent to Z");
        assertTrue(reasoner.getParents(nid(y)).contains(nid(x)), "Y meets X's definition, so it is under X");
        assertTrue(reasoner.getChildren(nid(x)).contains(nid(y)));
    }

    /**
     * The retirement KEC describes, done to the stated forms, with the reasoner as it is: the
     * concept's own version is retired, its stated definition stays active and becomes primitive,
     * and the active concept that named it is moved out from under it. The reasoner then places
     * nothing under the retired concept, and the retired concept keeps its place in the hierarchy.
     */
    @Test
    void retirementThatMakesTheDefinitionPrimitiveLeavesNothingUnderTheConcept() throws Exception {
        PublicId q = id("Q3"), r = id("R3"), x = id("X3"), y = id("Y3"), w = id("W3");
        long now = System.currentTimeMillis();
        Stamp defined = new ActiveStamp(now - 2_000, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
        Stamp retired = new InactiveStamp(now - 1_000, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
        Stamp restated = new ActiveStamp(now - 1_000, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
        StoreWriter writer = new StoreWriter(Calculators.Stamp.DevelopmentLatest());
        EntityService.get().beginLoadPhase();
        try {
            for (PublicId concept : new PublicId[] {q, r, x, y, w}) {
                writer.concept(defined, concept);
            }
            writer.statedParent(defined, q, KernelConcept.ROOT_VERTEX.publicId());
            writer.statedParent(defined, r, KernelConcept.ROOT_VERTEX.publicId());
            // X was defined as exactly a Q that is an R; Y, primitive, is a Q and an R; W named X.
            sufficient(writer, defined, x, q, r);
            writer.statedParents(defined, y, List.of(q, r));
            writer.statedParent(defined, w, x);
            // The retirement: X itself is retired, its stated definition stays active and becomes
            // primitive, and W is moved out from under X to X's parents.
            writer.concept(retired, x);
            writer.statedParents(restated, x, List.of(q, r));
            writer.statedParents(restated, w, List.of(q, r));
        } finally {
            EntityService.get().endLoadPhase();
        }
        assertFalse(Calculators.View.Default().latest(nid(x)).get().active(), "X is retired");
        ReasonerService reasoner = classified();
        assertEquals(LongSets.immutable.of(nid(q), nid(r)), reasoner.getParents(nid(x)), "X keeps its place");
        assertNotNull(reasoner.getNecessaryNormalForm(nid(x)), "X keeps an inferred form");
        assertTrue(reasoner.getChildren(nid(x)).isEmpty(), "nothing under X");
        assertEquals(LongSets.immutable.of(nid(q), nid(r)), reasoner.getParents(nid(y)), "Y is not under X");
        assertEquals(LongSets.immutable.of(nid(q), nid(r)), reasoner.getParents(nid(w)), "W, moved out");
    }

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

    /** Writes a stated definition saying the concept is exactly what is each of the parents. */
    private static void sufficient(StoreWriter writer, Stamp stamp, PublicId concept, PublicId... parents) {
        LogicalExpressionBuilder leb = new LogicalExpressionBuilder();
        LogicalAxiom.Atom[] conjuncts = new LogicalAxiom.Atom[parents.length];
        for (int i = 0; i < parents.length; i++) {
            conjuncts[i] = leb.ConceptAxiom(EntityProxy.Concept.make(parents[i]));
        }
        leb.SufficientSet(leb.And(Lists.immutable.of(conjuncts)));
        writer.semantic(stamp, axiomsId(concept), KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN, nid(concept),
                Lists.immutable.of((DiTreeEntity) leb.build().sourceGraph()));
    }

    private static PublicId axiomsId(PublicId concept) {
        return PublicIds.of(UuidT5Generator.get(concept.asUuidArray()[0], "stated axioms"));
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
