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
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.EntityVersion;
import dev.ikm.tinkar.entity.transaction.StampedWriter;
import dev.ikm.tinkar.fixtures.TestConstants;
import dev.ikm.tinkar.integration.helper.DataStore;
import dev.ikm.tinkar.integration.helper.TestHelper;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import dev.ikm.tinkar.terms.State;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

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
