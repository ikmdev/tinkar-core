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
import dev.ikm.tinkar.common.id.LongIds;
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
import dev.ikm.tinkar.coordinate.Coordinates;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.view.ViewCoordinateRecord;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculatorWithCache;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.builder.ActiveStamp;
import dev.ikm.tinkar.entity.builder.Stamp;
import dev.ikm.tinkar.entity.load.LoadEntitiesFromProtobufFile;
import dev.ikm.tinkar.importer.StoreWriter;
import dev.ikm.tinkar.reasoner.service.ClassifierResults;
import dev.ikm.tinkar.reasoner.service.InferredFormAtMoment;
import dev.ikm.tinkar.reasoner.service.InferredResultsWriter;
import dev.ikm.tinkar.reasoner.service.ReasonerService;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import org.eclipse.collections.api.factory.Lists;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An input that has its own inferred parents at a moment's own path and time: the reasoner leaves
 * them, reports how its result differs, and with the fix-up option writes its result a minute
 * after, unless a stated definition changes within that minute (KEC's ruling, 2026-12-12).
 *
 * <p>The store is the starter set with an input's concepts on two dates. On each date a concept
 * comes with inferred parents from the input that are not the reasoner's:
 *
 * <ul>
 * <li>First date: P is a kind of the root, and A a kind of P. The input gives A the root as its
 * inferred parent.</li>
 * <li>Second date: B is a kind of P, and the input gives B the root as its inferred parent. Half a
 * minute later Q, new, is a kind of P.</li>
 * </ul>
 *
 * <p>The first date is classified twice without the option, then twice with it; the second date
 * once with it. Everything runs before the first test.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class InferredFormAtMomentIT {

    private static final UUID NAMESPACE = UUID.fromString("0b6f3c2a-9d4e-5f71-a8c3-4e2d1b9f7a60");

    private static final long FIRST = Instant.parse("2026-02-01T00:00:00Z").toEpochMilli();
    private static final long SECOND = Instant.parse("2026-03-01T00:00:00Z").toEpochMilli();
    private static final long MINUTE = 60_000;

    private final PublicId p = id("P");
    private final PublicId a = id("A");
    private final PublicId b = id("B");
    private final PublicId q = id("Q");

    private ClassifierResults first;
    private ClassifierResults firstAgain;
    private ClassifierResults firstFixed;
    private ClassifierResults firstFixedAgain;
    private ClassifierResults secondFixed;

    @BeforeAll
    void loadWriteAndClassify() throws Exception {
        CachingService.clearAll();
        ServiceProperties.set(ServiceKeys.DATA_STORE_ROOT,
                Files.createDirectories(Path.of("target", "stores", getClass().getSimpleName())).toFile());
        PrimitiveData.selectControllerByName("Load Memory-Only 64-bit Store");
        PrimitiveData.start();
        new LoadEntitiesFromProtobufFile(Path.of("target", "data", "ike-starter-set-unreasoned-pb.zip").toFile())
                .compute();

        StoreWriter writer = new StoreWriter(Calculators.Stamp.DevelopmentLatest());
        EntityService.get().beginLoadPhase();
        try {
            Stamp first = active(FIRST);
            for (PublicId concept : new PublicId[] {p, a}) {
                writer.concept(first, concept);
            }
            writer.statedParent(first, p, KernelConcept.ROOT_VERTEX.publicId());
            writer.statedParent(first, a, p);
            inputParents(writer, first, a, KernelConcept.ROOT_VERTEX.nid());

            Stamp second = active(SECOND);
            writer.concept(second, b);
            writer.statedParent(second, b, p);
            inputParents(writer, second, b, KernelConcept.ROOT_VERTEX.nid());

            Stamp halfAMinuteLater = active(SECOND + MINUTE / 2);
            writer.concept(halfAMinuteLater, q);
            writer.statedParent(halfAMinuteLater, q, p);
        } finally {
            EntityService.get().endLoadPhase();
        }

        first = classify(at(FIRST), false);
        firstAgain = classify(at(FIRST), false);
        firstFixed = classify(at(FIRST), true);
        firstFixedAgain = classify(at(FIRST), true);
        secondFixed = classify(at(SECOND), true);
    }

    @AfterAll
    void stop() {
        PrimitiveData.stop();
    }

    @Test
    @DisplayName("The input's inferred parents at the moment are left, and the reasoner's are reported")
    void inputsFormIsLeftAndReported() {
        SemanticEntityVersion there = navigation(at(FIRST), a);
        assertEquals(KernelConcept.USER.nid(), there.stamp().authorNid(), "the input's version");
        assertEquals(Set.of(KernelConcept.ROOT_VERTEX.nid()), parents(at(FIRST), a));
        assertEquals(1, versionsAt(a, FIRST), "one version at the moment's position");

        for (ClassifierResults results : List.of(first, firstAgain)) {
            assertEquals(1, results.getFormsAtMoment().size(), "one result left");
            InferredFormAtMoment form = results.getFormsAtMoment().getFirst();
            assertEquals(nid(a), form.conceptNid());
            assertEquals(InferredFormAtMoment.Kind.NAVIGATION, form.kind());
            assertEquals(KernelConcept.USER.nid(), form.authorNid());
            assertEquals(InferredFormAtMoment.Outcome.LEFT, form.outcome());
            assertTrue(form.difference().contains("parents: the reasoner adds " + PrimitiveData.text(nid(p))),
                    form.difference());
            assertTrue(form.difference().contains("takes away " + PrimitiveData.text(KernelConcept.ROOT_VERTEX.nid())),
                    form.difference());
            assertTrue(!results.getConceptsWithNavigationChanges().contains(nid(a)), "A's parents not written");
        }
        assertEquals(Set.of(nid(a)), children(at(FIRST), p), "the rest is written as usual");
    }

    @Test
    @DisplayName("With the fix-up option the reasoner's parents are written a minute after")
    void fixUpWritesAMinuteAfter() {
        InferredFormAtMoment form = firstFixed.getFormsAtMoment().getFirst();
        assertEquals(InferredFormAtMoment.Outcome.WRITTEN_A_MINUTE_AFTER, form.outcome());
        assertTrue(firstFixed.getConceptsWithNavigationChanges().contains(nid(a)));

        SemanticEntityVersion fixed = navigation(at(FIRST + MINUTE), a);
        assertEquals(FIRST + MINUTE, fixed.stamp().time(), "a minute after the moment");
        assertEquals(KernelConcept.DEVELOPMENT_PATH.nid(), fixed.stamp().pathNid(), "on the moment's path");
        assertEquals(at(FIRST).logicCoordinate().classifierNid(), fixed.stamp().authorNid(), "the classifier");
        assertEquals(Set.of(nid(p)), parents(at(FIRST + MINUTE), a));
        assertEquals(Set.of(KernelConcept.ROOT_VERTEX.nid()), parents(at(FIRST), a), "the moment is as the input had it");
    }

    @Test
    @DisplayName("A second run with the fix-up option writes nothing")
    void secondFixUpWritesNothing() {
        InferredFormAtMoment form = firstFixedAgain.getFormsAtMoment().getFirst();
        assertEquals(InferredFormAtMoment.Outcome.ALREADY_WRITTEN_A_MINUTE_AFTER, form.outcome());
        assertEquals(0, firstFixedAgain.getConceptsWithNavigationChanges().size());
        assertEquals(0, firstFixedAgain.getConceptsWithInferredChanges().size());
        assertEquals(1, versionsAt(a, FIRST + MINUTE), "one version a minute after");
    }

    @Test
    @DisplayName("No fix-up when a stated definition changes within the minute")
    void noFixUpWhenAChangeFollowsWithinTheMinute() {
        List<InferredFormAtMoment> forms = secondFixed.getFormsAtMoment()
                .select(form -> form.conceptNid() == nid(b)).castToList();
        assertEquals(1, forms.size());
        assertEquals(InferredFormAtMoment.Outcome.LEFT_CHANGE_WITHIN_THE_MINUTE, forms.getFirst().outcome());
        assertEquals(Set.of(KernelConcept.ROOT_VERTEX.nid()), parents(at(SECOND + MINUTE), b), "nothing written after");
        assertEquals(0, versionsAt(b, SECOND + MINUTE));
    }

    /** Gives the concept inferred parents from the input, under the input's stamp. */
    private void inputParents(StoreWriter writer, Stamp stamp, PublicId concept, long parentNid) {
        writer.semantic(stamp,
                PublicIds.of(UuidT5Generator.singleSemanticUuid(KernelPattern.INFERRED_NAVIGATION_PATTERN.publicId(), concept)),
                KernelPattern.INFERRED_NAVIGATION_PATTERN, nid(concept),
                Lists.immutable.of(LongIds.set.empty(), LongIds.set.of(parentNid)));
    }

    /** The default view, on the development path, at a time. */
    private static ViewCoordinateRecord at(long time) {
        ViewCoordinateRecord latest = Coordinates.View.DefaultView();
        return latest.withStampCoordinate(latest.stampCoordinate().withStampPositionTime(time));
    }

    private static ClassifierResults classify(ViewCoordinateRecord view, boolean fixUp) throws Exception {
        System.setProperty(InferredResultsWriter.FIX_UP_PROPERTY, Boolean.toString(fixUp));
        try {
            ReasonerService reasoner = PluggableService.load(ReasonerService.class).stream().findFirst().orElseThrow().get();
            reasoner.init(ViewCalculatorWithCache.getCalculator(view), KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN,
                    KernelPattern.EL_PLUS_PLUS_INFERRED_AXIOMS_PATTERN);
            reasoner.extractData(quiet());
            reasoner.loadData(quiet());
            reasoner.computeInferences();
            reasoner.buildNecessaryNormalForm();
            return reasoner.writeInferredResults();
        } finally {
            System.clearProperty(InferredResultsWriter.FIX_UP_PROPERTY);
        }
    }

    private static SemanticEntity<SemanticEntityVersion> navigationSemantic(PublicId concept) {
        List<SemanticEntity<SemanticEntityVersion>> semantics = EntityService.get()
                .semanticsForComponentOfPattern(nid(concept), KernelPattern.INFERRED_NAVIGATION_PATTERN.nid()).toList();
        assertEquals(1, semantics.size(), "one navigation semantic for the concept");
        return semantics.getFirst();
    }

    private static SemanticEntityVersion navigation(ViewCoordinateRecord view, PublicId concept) {
        Latest<SemanticEntityVersion> latest = ViewCalculatorWithCache.getCalculator(view).latest(navigationSemantic(concept));
        return latest.orElseThrow(() -> new AssertionError("no navigation read for " + PrimitiveData.text(nid(concept))));
    }

    /** How many versions of the concept's navigation semantic are on the development path at the time. */
    private static long versionsAt(PublicId concept, long time) {
        return navigationSemantic(concept).versions().stream()
                .filter(version -> version.stamp().time() == time
                        && version.stamp().pathNid() == KernelConcept.DEVELOPMENT_PATH.nid())
                .count();
    }

    private static Set<Long> parents(ViewCoordinateRecord view, PublicId concept) {
        return members(view, concept, 1);
    }

    private static Set<Long> children(ViewCoordinateRecord view, PublicId concept) {
        return members(view, concept, 0);
    }

    private static Set<Long> members(ViewCoordinateRecord view, PublicId concept, int field) {
        Set<Long> members = new HashSet<>();
        for (long nid : ((LongIdSet) navigation(view, concept).fieldValues().get(field)).toArray()) {
            members.add(nid);
        }
        return members;
    }

    private static Stamp active(long time) {
        return new ActiveStamp(time, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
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
