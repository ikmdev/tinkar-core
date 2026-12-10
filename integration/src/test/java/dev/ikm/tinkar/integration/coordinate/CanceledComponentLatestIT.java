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
package dev.ikm.tinkar.integration.coordinate;

import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.coordinate.Calculators;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.stamp.calculator.StampCalculatorWithCache;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculator;
import dev.ikm.tinkar.entity.ConceptRecord;
import dev.ikm.tinkar.entity.Entity;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.EntityVersion;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.SemanticRecord;
import dev.ikm.tinkar.entity.StampEntity;
import dev.ikm.tinkar.entity.transaction.StampedWriter;
import dev.ikm.tinkar.entity.transaction.Transaction;
import dev.ikm.tinkar.fixtures.TestConstants;
import dev.ikm.tinkar.integration.helper.DataStore;
import dev.ikm.tinkar.integration.helper.TestHelper;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import dev.ikm.tinkar.terms.State;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.eclipse.collections.api.factory.Lists;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link StampCalculatorWithCache} reads a component whose every version was canceled
 * (IKE-Network/ike-issues#1444), against the reasoned IKE starter set in a real ephemeral store.
 * A new component written under a pending stamp and then canceled, as a discarded proposal is,
 * keeps its record. A store reads a record without its canceled versions, so that record reads
 * with no versions. The component has no latest version, which is what the calculator answers
 * for a record read before the cancel, whose canceled version is on no route.
 *
 * <p>The calculator threw {@code No versions for: PatternRecord} instead. Komet reads the latest
 * version of every pattern when a journal opens, so one discarded pattern proposal kept every
 * journal of that knowledge base from opening.
 *
 * <p>The answer is the same by every read of the latest version: of the record, of the nid through
 * the calculator's cache, of the nid past that cache, and through a view. It is the same whether a
 * {@link StampedWriter} or a {@link Transaction} was canceled, and for a version the calculator
 * had answered, and so cached, before the cancel. A walk over every concept, or over every
 * semantic of a pattern, that asks for each latest version reads past the canceled one. A
 * discarded proposal is an everyday act, so every such walk meets these records.
 */
class CanceledComponentLatestIT {

    @BeforeAll
    static void loadReasonedStarterSet() {
        TestHelper.startDataBase(DataStore.EPHEMERAL_STORE);
        TestHelper.loadDataFile(TestConstants.PB_STARTER_DATA_REASONED);
    }

    @AfterAll
    static void stop() {
        TestHelper.stopDatabase();
    }

    @Test
    @DisplayName("A pattern whose only version was canceled has no latest version")
    void aPatternWhoseOnlyVersionWasCanceledHasNoLatestVersion() {
        long pattern = canceledPattern("canceled pattern latest probe");
        assertTrue(EntityHandle.get(pattern).expectEntity().versions().isEmpty(),
                "the store reads the pattern's record without its canceled version");

        Latest<EntityVersion> latest = Calculators.Stamp.DevelopmentLatest().latest(pattern);

        assertFalse(latest.isPresent(), "nothing of a canceled pattern is on a route");
    }

    @Test
    @DisplayName("A concept whose only version was canceled has no latest version")
    void aConceptWhoseOnlyVersionWasCanceledHasNoLatestVersion() {
        long concept;
        try (StampedWriter writer = openPending("canceled concept latest probe")) {
            concept = writer.concept(PublicIds.newRandom());
            writer.cancel();
        }
        assertTrue(EntityHandle.get(concept).expectEntity().versions().isEmpty(),
                "the store reads the concept's record without its canceled version");

        Latest<EntityVersion> latest = Calculators.Stamp.DevelopmentLatest().latest(concept);

        assertFalse(latest.isPresent(), "nothing of a canceled concept is on a route");
    }

    @Test
    @DisplayName("A semantic whose only version was canceled has no latest version")
    void aSemanticWhoseOnlyVersionWasCanceledHasNoLatestVersion() {
        long semantic;
        try (StampedWriter writer = openPending("canceled semantic latest probe")) {
            semantic = writer.semantic(PublicIds.newRandom(), KernelPattern.COMMENT_PATTERN.publicId(),
                    KernelConcept.USER.publicId(), "canceled");
            writer.cancel();
        }
        assertTrue(EntityHandle.get(semantic).expectEntity().versions().isEmpty(),
                "the store reads the semantic's record without its canceled version");

        Latest<EntityVersion> latest = Calculators.Stamp.DevelopmentLatest().latest(semantic);

        assertFalse(latest.isPresent(), "nothing of a canceled semantic is on a route");
    }

    @Test
    @DisplayName("Reading the latest version of every pattern reads past a canceled one")
    void readingEveryPatternsLatestVersionReadsPastACanceledOne() {
        long canceled = canceledPattern("canceled pattern walk probe");
        StampCalculatorWithCache calculator = Calculators.Stamp.DevelopmentLatest();
        Set<Long> visited = new HashSet<>();
        Set<Long> withLatestVersion = new HashSet<>();

        EntityService.get().forEachPatternEntity(pattern -> {
            visited.add(pattern.nid());
            if (calculator.latest(pattern).isPresent()) {
                withLatestVersion.add(pattern.nid());
            }
        });

        assertTrue(visited.contains(canceled), "the canceled pattern keeps its record, so the walk reaches it");
        assertFalse(withLatestVersion.contains(canceled), "the canceled pattern has no latest version");
        assertTrue(withLatestVersion.contains(KernelPattern.DESCRIPTION_PATTERN.nid()),
                "the starter set's patterns are read as before");
    }

    @Test
    @DisplayName("Every read of the latest version answers none for a concept whose writer was canceled")
    void everyLatestReadAnswersNoneForAConceptWhoseWriterWasCanceled() {
        long concept;
        try (StampedWriter writer = openPending("canceled concept every read probe")) {
            concept = writer.concept(PublicIds.newRandom());
            writer.cancel();
        }

        assertNoLatestVersionByAnyRead(concept);
    }

    @Test
    @DisplayName("Every read of the latest version answers none for a semantic whose writer was canceled")
    void everyLatestReadAnswersNoneForASemanticWhoseWriterWasCanceled() {
        long semantic;
        try (StampedWriter writer = openPending("canceled semantic every read probe")) {
            semantic = writer.semantic(PublicIds.newRandom(), KernelPattern.COMMENT_PATTERN.publicId(),
                    KernelConcept.USER.publicId(), "canceled");
            writer.cancel();
        }

        assertNoLatestVersionByAnyRead(semantic);
    }

    @Test
    @DisplayName("Every read of the latest version answers none for a concept whose transaction was canceled")
    void everyLatestReadAnswersNoneForAConceptWhoseTransactionWasCanceled() {
        Transaction transaction = Transaction.make("canceled concept transaction probe");
        ConceptRecord concept = ConceptRecord.build(UUID.randomUUID(), pendingStamp(transaction).lastVersion());
        EntityService.get().putEntity(concept);
        transaction.addComponent(concept);

        assertEquals(1, transaction.cancel(), "the transaction cancels its one stamp");

        assertNoLatestVersionByAnyRead(concept.nid());
    }

    @Test
    @DisplayName("Every read of the latest version answers none for a semantic whose transaction was canceled")
    void everyLatestReadAnswersNoneForASemanticWhoseTransactionWasCanceled() {
        Transaction transaction = Transaction.make("canceled semantic transaction probe");
        SemanticRecord semantic = SemanticRecord.build(UUID.randomUUID(), KernelPattern.COMMENT_PATTERN.nid(),
                KernelConcept.USER.nid(), pendingStamp(transaction).lastVersion(), Lists.immutable.<Object>of("canceled"));
        EntityService.get().putEntity(semantic);
        transaction.addComponent(semantic);

        assertEquals(1, transaction.cancel(), "the transaction cancels its one stamp");

        assertNoLatestVersionByAnyRead(semantic.nid());
    }

    @Test
    @DisplayName("A latest version answered before the cancel is not answered after it")
    void aLatestVersionAnsweredBeforeTheCancelIsNotAnsweredAfterIt() {
        StampCalculatorWithCache calculator = Calculators.Stamp.DevelopmentLatest();
        ViewCalculator view = Calculators.View.Default();
        try (StampedWriter writer = openPending("canceled after a cached read probe")) {
            long concept = writer.concept(PublicIds.newRandom());
            long semantic = writer.semantic(PublicIds.newRandom(), KernelPattern.COMMENT_PATTERN.publicId(),
                    KernelConcept.USER.publicId(), "canceled");
            // The calculator keeps these answers by nid until the store announces a change.
            assertTrue(calculator.latest(concept).isPresent(), "an uncommitted concept is on the route");
            assertTrue(calculator.latest(semantic).isPresent(), "an uncommitted semantic is on the route");
            assertTrue(view.latest(semantic).isPresent(), "and a view reads it too");
            Entity<?> conceptBefore = EntityHandle.get(concept).expectEntity();
            Entity<?> semanticBefore = EntityHandle.get(semantic).expectEntity();

            writer.cancel();

            assertNoLatestVersionByAnyRead(concept);
            assertNoLatestVersionByAnyRead(semantic);
            // A record read before the cancel still holds the version; its stamp is canceled now.
            assertEquals(1, conceptBefore.versions().size());
            assertFalse(calculator.latest(conceptBefore).isPresent(),
                    "the concept's canceled version is on no route");
            assertEquals(1, semanticBefore.versions().size());
            assertFalse(calculator.latest(semanticBefore).isPresent(),
                    "the semantic's canceled version is on no route");
        }
    }

    @Test
    @DisplayName("A semantic whose newest version was canceled reads at the version before it")
    void aSemanticWhoseNewestVersionWasCanceledReadsAtTheVersionBeforeIt() {
        PublicId semanticId = PublicIds.newRandom();
        long semantic;
        try (StampedWriter writer = openPending("committed comment probe")) {
            semantic = writer.semantic(semanticId, KernelPattern.COMMENT_PATTERN.publicId(),
                    KernelConcept.USER.publicId(), "kept");
            writer.commit();
        }
        StampCalculatorWithCache calculator = Calculators.Stamp.DevelopmentLatest();
        ViewCalculator view = Calculators.View.Default();
        try (StampedWriter writer = openPending("canceled revision probe")) {
            writer.semantic(semanticId, KernelPattern.COMMENT_PATTERN.publicId(),
                    KernelConcept.USER.publicId(), "discarded");
            assertEquals("discarded", comment(calculator.latest(semantic)), "the revision is read while it is pending");
            assertEquals("discarded", comment(view.latest(semantic)));

            writer.cancel();
        }

        assertEquals("kept", comment(calculator.latest(semantic)), "by nid, through the calculator's cache");
        assertEquals("kept", comment(calculator.latestNoCache(semantic)), "by nid, past the cache");
        assertEquals("kept", comment(calculator.latest(EntityHandle.get(semantic).expectEntity())), "of the record");
        assertEquals("kept", comment(view.latest(semantic)), "through a view");
        assertEquals("kept", comment(view.latestNoCache(semantic)), "through a view, past the cache");
    }

    @Test
    @DisplayName("Reading the latest version of every concept reads past a canceled one")
    void readingEveryConceptsLatestVersionReadsPastACanceledOne() {
        long canceled;
        try (StampedWriter writer = openPending("canceled concept walk probe")) {
            canceled = writer.concept(PublicIds.newRandom());
            writer.cancel();
        }
        StampCalculatorWithCache calculator = Calculators.Stamp.DevelopmentLatest();
        Set<Long> visited = new HashSet<>();
        Set<Long> withLatestVersion = new HashSet<>();

        EntityService.get().forEachConceptEntity(concept -> {
            visited.add(concept.nid());
            if (calculator.latest(concept).isPresent()) {
                withLatestVersion.add(concept.nid());
            }
        });

        assertTrue(visited.contains(canceled), "the canceled concept keeps its record, so the walk reaches it");
        assertFalse(withLatestVersion.contains(canceled), "the canceled concept has no latest version");
        assertTrue(withLatestVersion.contains(KernelConcept.USER.nid()),
                "the starter set's concepts are read as before");
    }

    @Test
    @DisplayName("Reading the latest version of every semantic of a pattern reads past a canceled one")
    void readingEverySemanticOfAPatternReadsPastACanceledOne() {
        long kept;
        try (StampedWriter writer = openPending("committed comment walk probe")) {
            kept = writer.semantic(PublicIds.newRandom(), KernelPattern.COMMENT_PATTERN.publicId(),
                    KernelConcept.USER.publicId(), "kept");
            writer.commit();
        }
        long canceled;
        try (StampedWriter writer = openPending("canceled comment walk probe")) {
            canceled = writer.semantic(PublicIds.newRandom(), KernelPattern.COMMENT_PATTERN.publicId(),
                    KernelConcept.USER.publicId(), "canceled");
            writer.cancel();
        }
        StampCalculatorWithCache calculator = Calculators.Stamp.DevelopmentLatest();
        long commentPattern = KernelPattern.COMMENT_PATTERN.nid();
        Set<Long> visited = new HashSet<>();
        Set<Long> withLatestVersion = new HashSet<>();

        EntityService.get().forEachSemanticOfPattern(commentPattern, semantic -> {
            visited.add(semantic.nid());
            if (calculator.latest(semantic).isPresent()) {
                withLatestVersion.add(semantic.nid());
            }
        });

        assertTrue(visited.contains(canceled), "the canceled semantic keeps its record, so the walk reaches it");
        assertFalse(withLatestVersion.contains(canceled), "the canceled semantic has no latest version");
        assertTrue(withLatestVersion.contains(kept), "a committed semantic of the pattern is read as before");

        // The calculator's own walks of a pattern, which ask for each latest version themselves.
        Set<Long> walked = new HashSet<>();
        calculator.forEachSemanticVersionOfPattern(commentPattern, (version, pattern) -> walked.add(version.nid()));
        assertTrue(walked.contains(kept));
        assertFalse(walked.contains(canceled));

        Set<Long> streamed = new HashSet<>();
        calculator.streamLatestVersionForPattern(commentPattern)
                .forEach(latest -> latest.ifPresent(version -> streamed.add(version.nid())));
        assertTrue(streamed.contains(kept));
        assertFalse(streamed.contains(canceled));
    }

    /**
     * Every read of a component's latest version, on a stamp calculator and on a view: each answers
     * none for a component that reads with no versions.
     */
    private static void assertNoLatestVersionByAnyRead(long nid) {
        Entity<?> record = EntityHandle.get(nid).expectEntity();
        assertTrue(record.versions().isEmpty(), "the store reads the record without its canceled version");

        StampCalculatorWithCache calculator = Calculators.Stamp.DevelopmentLatest();
        assertFalse(calculator.latest(record).isPresent(), "of the record");
        assertFalse(calculator.latest(nid).isPresent(), "by nid, through the calculator's cache");
        assertFalse(calculator.latestNoCache(nid).isPresent(), "by nid, past the cache");
        assertFalse(calculator.isLatestActive(nid), "a component with no latest version is not active");
        assertTrue(calculator.getVersionGraphList(record).isEmpty(), "it has no version graph");

        ViewCalculator view = Calculators.View.Default();
        assertFalse(view.latest(record).isPresent(), "of the record, through a view");
        assertFalse(view.latest(nid).isPresent(), "by nid, through a view");
        assertFalse(view.latestNoCache(nid).isPresent(), "by nid, through a view, past the cache");
    }

    /** The text of a comment semantic's latest version. */
    private static String comment(Latest<? extends EntityVersion> latest) {
        assertTrue(latest.isPresent(), "the semantic has a latest version");
        return (String) ((SemanticEntityVersion) latest.get()).fieldValues().get(0);
    }

    /** A stamp of a transaction that stays uncommitted until the transaction commits or is canceled. */
    private static StampEntity<?> pendingStamp(Transaction transaction) {
        return transaction.getStamp(State.ACTIVE, KernelConcept.USER, KernelConcept.PRIMORDIAL_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
    }

    /** A new pattern written under a pending stamp and canceled, as a discarded pattern proposal is. */
    private static long canceledPattern(String name) {
        PublicId patternId = PublicIds.newRandom();
        try (StampedWriter writer = openPending(name)) {
            long pattern = writer.pattern(patternId, KernelConcept.LANGUAGE, KernelConcept.ENGLISH_LANGUAGE,
                    StampedWriter.field(KernelConcept.TEXT_FOR_DESCRIPTION, KernelConcept.LANGUAGE, KernelConcept.STRING));
            writer.cancel();
            return pattern;
        }
    }

    /** A writer whose stamp stays uncommitted until it commits, and is canceled if it does not. */
    private static StampedWriter openPending(String name) {
        return StampedWriter.open(name, State.ACTIVE, KernelConcept.USER, KernelConcept.PRIMORDIAL_MODULE,
                KernelConcept.DEVELOPMENT_PATH);
    }
}
