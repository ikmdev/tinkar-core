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
import dev.ikm.tinkar.coordinate.Coordinates;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.view.ViewCoordinateRecord;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculatorWithCache;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.builder.ActiveStamp;
import dev.ikm.tinkar.entity.builder.InactiveStamp;
import dev.ikm.tinkar.entity.builder.Stamp;
import dev.ikm.tinkar.entity.load.LoadEntitiesFromProtobufFile;
import dev.ikm.tinkar.importer.StoreWriter;
import dev.ikm.tinkar.reasoner.service.ClassifierResults;
import dev.ikm.tinkar.reasoner.service.ReasonerService;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import dev.ikm.tinkar.common.id.LongIds;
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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The reasoner's results are written where the stated definitions were read: on the view's path,
 * at the view's time. A view at an earlier moment then reads the results of that moment, a second
 * classification there writes nothing, and a concept whose stated definition is retired at a
 * moment has no inferred form from that moment on. Nor has a concept that never had a stated form.
 *
 * <p>The store is the starter set with five concepts whose stated definitions change on four
 * dates. It is classified at Latest first, as a knowledge base that was only ever classified at
 * Latest, and then at each date in time order.
 *
 * <ul>
 * <li>Before the first date: D, with no stated definition, has inferred parents from an input.</li>
 * <li>First date: P is a kind of the root; A and B are kinds of P.</li>
 * <li>Second date: B becomes a kind of A; C, new, is a kind of P.</li>
 * <li>Third date: the definitions of A and of C are retired. B still names A.</li>
 * <li>Fourth date, written and classified after the rest: C is a kind of P again.</li>
 * </ul>
 *
 * <p>Everything is written and classified before the first test, and what Latest read before the
 * fourth date was written is kept, so the tests run in any order.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class InferredResultsAtMomentIT {

    private static final UUID NAMESPACE = UUID.fromString("7c0d6a1e-52b3-5b9e-8f4d-2a1e9c3b6d58");

    private static final long FIRST = Instant.parse("2026-02-01T00:00:00Z").toEpochMilli();
    private static final long SECOND = Instant.parse("2026-03-01T00:00:00Z").toEpochMilli();
    private static final long THIRD = Instant.parse("2026-04-01T00:00:00Z").toEpochMilli();
    private static final long FOURTH = Instant.parse("2026-05-01T00:00:00Z").toEpochMilli();
    /** The time of an input's inferred parents for D, which has no stated definition. */
    private static final long BEFORE = Instant.parse("2026-01-15T00:00:00Z").toEpochMilli();
    /** A time with no change of its own, between the first date and the second. */
    private static final long BETWEEN = Instant.parse("2026-02-11T00:00:00Z").toEpochMilli();

    private final PublicId p = id("P");
    private final PublicId a = id("A");
    private final PublicId b = id("B");
    private final PublicId c = id("C");
    private final PublicId d = id("D");

    private ClassifierResults firstAgain;
    private ClassifierResults between;
    private ClassifierResults thirdAgain;
    private ClassifierResults latestAgain;
    /** What Latest read for C after the third date and before the fourth was written. */
    private boolean inferredDefinitionOfRetiredActiveAtLatest;
    private Set<Long> parentsOfRetiredAtLatest;
    private ClassifierResults latestAfterFourth;
    private ClassifierResults latestAfterFourthAgain;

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
            // D has inferred parents from an input, and has never had a stated definition.
            Stamp before = active(BEFORE);
            writer.concept(before, d);
            writer.semantic(before,
                    PublicIds.of(UuidT5Generator.singleSemanticUuid(KernelPattern.INFERRED_NAVIGATION_PATTERN.publicId(), d)),
                    KernelPattern.INFERRED_NAVIGATION_PATTERN, nid(d),
                    Lists.immutable.of(LongIds.set.empty(), LongIds.set.of(KernelConcept.ROOT_VERTEX.nid())));

            Stamp first = active(FIRST);
            for (PublicId concept : new PublicId[] {p, a, b}) {
                writer.concept(first, concept);
            }
            writer.statedParent(first, p, KernelConcept.ROOT_VERTEX.publicId());
            writer.statedParent(first, a, p);
            writer.statedParent(first, b, p);

            Stamp second = active(SECOND);
            writer.concept(second, c);
            writer.statedParent(second, b, a);
            writer.statedParent(second, c, p);

            Stamp third = new InactiveStamp(THIRD, KernelConcept.USER, KernelConcept.SOLOR_OVERLAY_MODULE,
                    KernelConcept.DEVELOPMENT_PATH);
            writer.statedParent(third, a, p);
            writer.statedParent(third, c, p);
        } finally {
            EntityService.get().endLoadPhase();
        }

        // A knowledge base classified once, at Latest: every result has the commit's time.
        classify(Coordinates.View.DefaultView());

        classify(at(FIRST));
        firstAgain = classify(at(FIRST));
        between = classify(at(BETWEEN));
        classify(at(SECOND));
        classify(at(THIRD));
        thirdAgain = classify(at(THIRD));
        latestAgain = classify(Coordinates.View.DefaultView());
        inferredDefinitionOfRetiredActiveAtLatest =
                inferredDefinition(Coordinates.View.DefaultView(), c).orElseThrow().active();
        parentsOfRetiredAtLatest = parents(Coordinates.View.DefaultView(), c);

        // The fourth date arrives after the knowledge base was classified to Latest.
        EntityService.get().beginLoadPhase();
        try {
            writer.statedParent(active(FOURTH), c, p);
        } finally {
            EntityService.get().endLoadPhase();
        }
        classify(at(FOURTH));
        latestAfterFourth = classify(Coordinates.View.DefaultView());
        latestAfterFourthAgain = classify(Coordinates.View.DefaultView());
    }

    @AfterAll
    void stop() {
        PrimitiveData.stop();
    }

    @Test
    @DisplayName("A view at a moment reads the reasoner's hierarchy of that moment")
    void viewAtAMomentReadsThatMomentsHierarchy() {
        assertEquals(Set.of(KernelConcept.ROOT_VERTEX.nid()), parents(at(FIRST), p));
        assertEquals(Set.of(nid(p)), parents(at(FIRST), a));
        assertEquals(Set.of(nid(p)), parents(at(FIRST), b), "B is a kind of P on the first date");
        assertEquals(Set.of(nid(a), nid(b)), children(at(FIRST), p));

        assertEquals(Set.of(nid(a)), parents(at(SECOND), b), "B is a kind of A from the second date");
        assertEquals(Set.of(nid(p)), parents(at(SECOND), c));
        assertEquals(Set.of(nid(a), nid(c)), children(at(SECOND), p));
        assertEquals(Set.of(nid(b)), children(at(SECOND), a));
    }

    @Test
    @DisplayName("The results have the view's path and time, and the classifier as author")
    void resultsHaveTheViewsPathAndTime() {
        ViewCoordinateRecord view = at(FIRST);
        for (SemanticEntityVersion version : List.of(inferredDefinition(view, a).orElseThrow(),
                navigation(view, a).orElseThrow())) {
            assertEquals(FIRST, version.stamp().time(), "the view's time");
            assertEquals(KernelConcept.DEVELOPMENT_PATH.nid(), version.stamp().pathNid(), "the view's path");
            assertEquals(view.logicCoordinate().classifierNid(), version.stamp().authorNid(), "the classifier");
            assertTrue(version.active());
        }
        SemanticEntityVersion changed = navigation(at(SECOND), b).orElseThrow();
        assertEquals(SECOND, changed.stamp().time(), "what changed on the second date has the second date");
        assertEquals(SECOND, navigation(at(SECOND), a).orElseThrow().stamp().time(),
                "A gained a child on the second date");
        assertEquals(FIRST, inferredDefinition(at(SECOND), a).orElseThrow().stamp().time(),
                "A's inferred definition did not change on the second date, and was not written again");
    }

    @Test
    @DisplayName("An inferred definition is written where the view reads none, though a later one exists")
    void writtenWhereNoEarlierResultIsRead() {
        // The classification at Latest ran first, so each inferred definition existed with a later
        // time when the first date was classified. A view there read none.
        for (PublicId concept : new PublicId[] {p, a, b}) {
            Optional<SemanticEntityVersion> definition = inferredDefinition(at(FIRST), concept);
            assertTrue(definition.isPresent() && definition.get().active(),
                    "an inferred definition on the first date for " + PrimitiveData.text(nid(concept)));
        }
    }

    @Test
    @DisplayName("A second classification at a moment writes nothing")
    void secondClassificationWritesNothing() {
        for (ClassifierResults again : List.of(firstAgain, thirdAgain, latestAgain)) {
            assertEquals(0, again.getConceptsWithInferredChanges().size(), "inferred definitions written again");
            assertEquals(0, again.getConceptsWithNavigationChanges().size(), "navigation written again");
        }
    }

    @Test
    @DisplayName("A view between two moments reads the results of the earlier one, and classifying there writes nothing")
    void viewBetweenMomentsReadsTheEarlier() {
        assertEquals(Set.of(nid(p)), parents(at(BETWEEN), b));
        assertEquals(FIRST, navigation(at(BETWEEN), b).orElseThrow().stamp().time());
        assertEquals(0, between.getConceptsWithInferredChanges().size());
        assertEquals(0, between.getConceptsWithNavigationChanges().size());
    }

    @Test
    @DisplayName("A concept whose stated definition is retired has no inferred form from that moment")
    void retiredConceptHasNoInferredForm() {
        SemanticEntityVersion before = inferredDefinition(at(SECOND), c).orElseThrow();
        assertTrue(before.active(), "C has an inferred definition on the second date");
        assertEquals(Set.of(nid(p)), parents(at(SECOND), c));

        SemanticEntityVersion after = inferredDefinition(at(THIRD), c).orElseThrow();
        assertFalse(after.active(), "C's inferred definition is retired on the third date");
        assertEquals(THIRD, after.stamp().time(), "retired at the moment the stated definition was");
        assertEquals(KernelConcept.DEVELOPMENT_PATH.nid(), after.stamp().pathNid());
        assertEquals(Set.of(), parents(at(THIRD), c), "no inferred parents");
        assertEquals(Set.of(), children(at(THIRD), c));
        assertEquals(Set.of(nid(a)), children(at(THIRD), p), "P no longer has C as a child");

        assertFalse(inferredDefinitionOfRetiredActiveAtLatest, "nor at Latest");
        assertEquals(Set.of(), parentsOfRetiredAtLatest);
    }

    @Test
    @DisplayName("A retired concept that an active definition still names keeps the inferred form of its last definition")
    void retiredConceptStillNamedKeepsItsInferredForm() {
        // The reasoner gives A the definition it last had, because B's active definition names it
        // (IKE-Network/ike-issues#1123). The reasoner has A, so its results stay.
        SemanticEntityVersion definition = inferredDefinition(at(THIRD), a).orElseThrow();
        assertTrue(definition.active());
        assertEquals(Set.of(nid(p)), parents(at(THIRD), a));
        assertEquals(Set.of(nid(a)), parents(at(THIRD), b));
    }

    @Test
    @DisplayName("A concept with no stated form has no inferred form")
    void noStatedFormNoInferredForm() {
        assertEquals(Set.of(KernelConcept.ROOT_VERTEX.nid()), parents(at(BEFORE), d), "the input's parents, before");
        SemanticEntityVersion emptied = navigation(at(FIRST), d).orElseThrow();
        assertEquals(FIRST, emptied.stamp().time(), "emptied at the first moment the reasoner ran");
        assertEquals(Set.of(), parents(at(FIRST), d));
        assertEquals(Set.of(), parents(Coordinates.View.DefaultView(), d), "and at Latest");
    }

    @Test
    @DisplayName("A concept defined again gets its inferred form back at that moment")
    void definedAgainGetsItsInferredFormBack() {
        SemanticEntityVersion definition = inferredDefinition(at(FOURTH), c).orElseThrow();
        assertTrue(definition.active(), "C has an inferred definition again");
        assertEquals(FOURTH, definition.stamp().time());
        assertEquals(Set.of(nid(p)), parents(at(FOURTH), c));
        assertEquals(Set.of(nid(a), nid(c)), children(at(FOURTH), p));
        // The third date is as it was.
        assertFalse(inferredDefinition(at(THIRD), c).orElseThrow().active());
        assertEquals(Set.of(nid(a)), children(at(THIRD), p));

        // At Latest, C's results are the fourth date's, the latest it has. P's are those of the
        // classification at Latest, which is later than every date and had no C: the next
        // classification at Latest writes P's children again.
        assertFalse(latestAfterFourth.getConceptsWithNavigationChanges().contains(nid(c)));
        assertTrue(latestAfterFourth.getConceptsWithNavigationChanges().contains(nid(p)));
        assertTrue(inferredDefinition(Coordinates.View.DefaultView(), c).orElseThrow().active());
        assertEquals(Set.of(nid(p)), parents(Coordinates.View.DefaultView(), c));
        assertEquals(Set.of(nid(a), nid(c)), children(Coordinates.View.DefaultView(), p));
        assertEquals(0, latestAfterFourthAgain.getConceptsWithInferredChanges().size());
        assertEquals(0, latestAfterFourthAgain.getConceptsWithNavigationChanges().size());
    }

    /** The default view, on the development path, at a time. */
    private static ViewCoordinateRecord at(long time) {
        ViewCoordinateRecord latest = Coordinates.View.DefaultView();
        return latest.withStampCoordinate(latest.stampCoordinate().withStampPositionTime(time));
    }

    private static ClassifierResults classify(ViewCoordinateRecord view) throws Exception {
        ReasonerService reasoner = PluggableService.load(ReasonerService.class).stream().findFirst().orElseThrow().get();
        reasoner.init(ViewCalculatorWithCache.getCalculator(view), KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN,
                KernelPattern.EL_PLUS_PLUS_INFERRED_AXIOMS_PATTERN);
        reasoner.extractData(quiet());
        reasoner.loadData(quiet());
        reasoner.computeInferences();
        reasoner.buildNecessaryNormalForm();
        return reasoner.writeInferredResults();
    }

    private static Optional<SemanticEntityVersion> inferredDefinition(ViewCoordinateRecord view, PublicId concept) {
        return latest(view, concept, KernelPattern.EL_PLUS_PLUS_INFERRED_AXIOMS_PATTERN.nid());
    }

    private static Optional<SemanticEntityVersion> navigation(ViewCoordinateRecord view, PublicId concept) {
        return latest(view, concept, KernelPattern.INFERRED_NAVIGATION_PATTERN.nid());
    }

    /** The version the view reads of the concept's one semantic of the pattern, when it reads one. */
    private static Optional<SemanticEntityVersion> latest(ViewCoordinateRecord view, PublicId concept, long patternNid) {
        List<SemanticEntity<SemanticEntityVersion>> semantics =
                EntityService.get().semanticsForComponentOfPattern(nid(concept), patternNid).toList();
        if (semantics.isEmpty()) {
            return Optional.empty();
        }
        assertEquals(1, semantics.size(), "one semantic of the pattern for the concept");
        Latest<SemanticEntityVersion> latest = ViewCalculatorWithCache.getCalculator(view).latest(semantics.getFirst());
        return latest.isPresent() ? Optional.of(latest.get()) : Optional.empty();
    }

    private static Set<Long> parents(ViewCoordinateRecord view, PublicId concept) {
        return members(view, concept, 1);
    }

    private static Set<Long> children(ViewCoordinateRecord view, PublicId concept) {
        return members(view, concept, 0);
    }

    private static Set<Long> members(ViewCoordinateRecord view, PublicId concept, int field) {
        SemanticEntityVersion version = navigation(view, concept).orElseThrow(
                () -> new AssertionError("no inferred navigation read for " + PrimitiveData.text(nid(concept))));
        Set<Long> members = new HashSet<>();
        for (long nid : ((LongIdSet) version.fieldValues().get(field)).toArray()) {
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
