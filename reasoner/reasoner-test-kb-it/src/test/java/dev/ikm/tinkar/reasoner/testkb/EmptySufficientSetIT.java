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
import dev.ikm.tinkar.entity.builder.Stamp;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiomSemantic;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpression;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpressionBuilder;
import dev.ikm.tinkar.importer.StoreWriter;
import dev.ikm.tinkar.reasoner.service.ReasonerService;
import dev.ikm.tinkar.terms.EntityProxy;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.primitive.ImmutableLongList;
import org.eclipse.collections.impl.factory.primitive.LongSets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A sufficient set with nothing in it is filtered out as the stated definitions are loaded into
 * the reasoner, with a warning (KEC, 2026-12-13: "Just filter it out on the load, maybe put a
 * waring out for empty sufficient set"). An author who adds a sufficient set and never fills it in
 * leaves one. Read as it stands it would make its concept equivalent to everything, every concept
 * and the root itself would be a kind of it, and the taxonomy would have no end: the pizza
 * knowledge base has 22 such versions in its history, and it could not be classified at every time
 * value. The stated definition itself is not changed.
 *
 * <p>A concept the filter leaves with no definition is, with a warning, not part of the reasoner
 * concept set (KEC, 2026-12-13): it is not classified, and no inferred form is written for it.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EmptySufficientSetIT {

    private static final UUID NAMESPACE = UUID.fromString("9c4e1f2a-6b3d-5e7f-8a91-0d2c4b6e8f13");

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

    /** Pizza as IKM's author left it for four seconds: a necessary set, and an empty sufficient set. */
    @Test
    void anEmptySufficientSetIsFilteredOutOnLoad() throws Exception {
        PublicId food = id("Food"), pizza = id("Pizza"), margherita = id("Margherita"), topping = id("Topping"),
                unfinished = id("Unfinished"), named = id("Named"), child = id("Child");
        Stamp stamp = new ActiveStamp(System.currentTimeMillis() - 1_000, KernelConcept.USER,
                KernelConcept.SOLOR_OVERLAY_MODULE, KernelConcept.DEVELOPMENT_PATH);
        StoreWriter writer = new StoreWriter(Calculators.Stamp.DevelopmentLatest());
        EntityService.get().beginLoadPhase();
        try {
            for (PublicId concept : new PublicId[] {food, pizza, margherita, topping, unfinished, named, child}) {
                writer.concept(stamp, concept);
            }
            writer.statedParent(stamp, food, KernelConcept.ROOT_VERTEX.publicId());
            writer.statedParent(stamp, topping, KernelConcept.ROOT_VERTEX.publicId());
            writer.statedParent(stamp, margherita, pizza);
            // Pizza: a kind of Food, with a sufficient set added and not yet filled in.
            LogicalExpressionBuilder leb = new LogicalExpressionBuilder();
            leb.NecessarySet(leb.And(Lists.immutable.of(leb.ConceptAxiom(EntityProxy.Concept.make(food)))));
            leb.SufficientSet(leb.And());
            stated(writer, stamp, pizza, leb);
            // Unfinished: an empty sufficient set and nothing else.
            LogicalExpressionBuilder only = new LogicalExpressionBuilder();
            only.SufficientSet(only.And());
            stated(writer, stamp, unfinished, only);
            // Named: the same, and a definition of another concept names it.
            LogicalExpressionBuilder alsoOnly = new LogicalExpressionBuilder();
            alsoOnly.SufficientSet(alsoOnly.And());
            stated(writer, stamp, named, alsoOnly);
            writer.statedParent(stamp, child, named);
        } finally {
            EntityService.get().endLoadPhase();
        }

        ReasonerService reasoner = classified();

        long root = KernelConcept.ROOT_VERTEX.nid();
        assertTrue(reasoner.getParents(root).isEmpty(), "the root is a kind of nothing");
        assertEquals(LongSets.immutable.of(nid(food)), reasoner.getParents(nid(pizza)));
        assertEquals(LongSets.immutable.of(nid(pizza)), reasoner.getParents(nid(margherita)));
        assertEquals(LongSets.immutable.of(root), reasoner.getParents(nid(topping)),
                "a concept the empty set does not name is not a kind of Pizza");
        ImmutableLongList reasonerSet = reasoner.getReasonerConceptSet();
        assertTrue(reasonerSet.contains(nid(pizza)), "Pizza, with its necessary set, is classified");
        assertFalse(reasonerSet.contains(nid(unfinished)),
                "a concept with only an empty sufficient set is not part of the reasoner set");
        assertFalse(reasonerSet.contains(nid(named)),
                "nor is one a definition names: that definition still has it, but it is not classified");
        assertTrue(reasonerSet.contains(nid(child)));
        assertEquals(LongSets.immutable.of(nid(named)), reasoner.getParents(nid(child)), "Child, as stated");

        LogicalExpression nnf = reasoner.getNecessaryNormalForm(nid(pizza));
        assertFalse(nnf.contains(LogicalAxiomSemantic.SUFFICIENT_SET),
                "Pizza is not a defined concept because of an empty sufficient set: " + nnf);
        assertTrue(nnf.contains(LogicalAxiomSemantic.NECESSARY_SET), nnf.toString());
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

    private static void stated(StoreWriter writer, Stamp stamp, PublicId concept, LogicalExpressionBuilder leb) {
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
