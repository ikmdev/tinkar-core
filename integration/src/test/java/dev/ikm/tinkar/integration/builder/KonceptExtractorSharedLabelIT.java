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
package dev.ikm.tinkar.integration.builder;

import network.ike.foundation.ike.bindings.IkeConcept;
import dev.ikm.tinkar.terms.EntityProxy;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.entity.builder.ActiveStamp;
import dev.ikm.tinkar.entity.builder.KnowledgeSet;
import dev.ikm.tinkar.entity.builder.KonceptExtractor;
import dev.ikm.tinkar.entity.builder.Stamp;
import dev.ikm.tinkar.integration.helper.DataStore;
import dev.ikm.tinkar.fixtures.TestConstants;
import dev.ikm.tinkar.integration.helper.TestHelper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link KonceptExtractor}'s identifiers for two extracted concepts that share a label: the
 * earliest-authored keeps the plain identifier and the later one takes its public id's first
 * eight hex digits, whatever order the store assigned their nids in. Before, the one met first
 * in nid order kept the plain identifier and the other took its nid, so the keys of a
 * knowledge base's {@code koncepts.yml} swapped from one build to the next.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class KonceptExtractorSharedLabelIT {

    private static final KnowledgeSet TEST_SET =
            KnowledgeSet.of("3c7e1a9f-5b2d-5e8a-9f4c-2d6b8e1a7c3f");

    // The same label, "Shared label probe", under two semantic tags.
    private static final String EARLIER_FQN = "Shared label probe (Test)";
    private static final String LATER_FQN = "Shared label probe (Other)";

    private static EntityProxy.Concept earlier;
    private static EntityProxy.Concept later;

    @BeforeAll
    static void composeAndWrite() {
        TestHelper.startDataBase(DataStore.EPHEMERAL_STORE);
        TestHelper.loadDataFile(TestConstants.PB_STARTER_DATA_REASONED);

        ActiveStamp first = Stamp.active("2020-01-01T00:00:00Z",
                KernelConcept.USER, IkeConcept.DEVELOPMENT_MODULE, KernelConcept.DEVELOPMENT_PATH);
        ActiveStamp second = Stamp.active("2021-01-01T00:00:00Z",
                KernelConcept.USER, IkeConcept.DEVELOPMENT_MODULE, KernelConcept.DEVELOPMENT_PATH);

        // The later-authored concept is declared, and so written, first: nid order and
        // authoring order disagree, as they did for the two koncepts that swapped.
        TEST_SET.concept(LATER_FQN).at(second).isA(IkeConcept.MODEL_CONCEPT);
        TEST_SET.concept(EARLIER_FQN).at(first).isA(IkeConcept.MODEL_CONCEPT);
        TEST_SET.write();

        earlier = TEST_SET.conceptRef(EARLIER_FQN);
        later = TEST_SET.conceptRef(LATER_FQN);
    }

    @AfterAll
    static void afterAll() {
        TestHelper.stopDatabase();
    }

    @Test
    @DisplayName("the earliest-authored keeps the plain identifier; the later one is told apart by public id")
    void sharedLabelIdentifiersFollowAuthoringNotNids() {
        String yaml = KonceptExtractor.extractYaml(null,
                nid -> nid == earlier.nid() || nid == later.nid());

        String laterKey = "SharedLabelProbe_"
                + later.publicId().leastUuid().toString().replace("-", "").substring(0, 8);
        String earlierBlock = entryBlock(yaml, "SharedLabelProbe");
        String laterBlock = entryBlock(yaml, laterKey);

        assertTrue(earlierBlock.contains(earlier.publicId().leastUuid().toString()),
                "the plain identifier must belong to the earliest-authored concept:\n" + yaml);
        assertTrue(laterBlock.contains(later.publicId().leastUuid().toString()),
                "the suffixed identifier must belong to the later concept:\n" + yaml);
        assertFalse(yaml.contains("SharedLabelProbe_" + Math.abs(later.nid())),
                "no identifier may carry a nid:\n" + yaml);
        assertTrue(yaml.indexOf("SharedLabelProbe:\n") < yaml.indexOf(laterKey + ":\n"),
                "entries sharing a label must be written in identifier order:\n" + yaml);
        assertEquals(yaml, KonceptExtractor.extractYaml(null,
                        nid -> nid == later.nid() || nid == earlier.nid()),
                "a second extraction must be identical");
    }

    /** The text from an entry's identifier header to the next blank line. */
    private static String entryBlock(String yaml, String identifier) {
        int start = yaml.indexOf(identifier + ":\n");
        assertTrue(start >= 0, identifier + " was not extracted at all:\n" + yaml);
        int end = yaml.indexOf("\n\n", start);
        return yaml.substring(start, end < 0 ? yaml.length() : end);
    }
}
