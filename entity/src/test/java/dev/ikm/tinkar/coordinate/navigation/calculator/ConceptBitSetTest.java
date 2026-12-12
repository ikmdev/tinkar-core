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
package dev.ikm.tinkar.coordinate.navigation.calculator;

import dev.ikm.tinkar.common.id.Nid;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The positions concepts are given, under both kinds of nid, and the sets built on them. No store is
 * read: a position is worked out from the nid, or handed out in the order nids are first seen.
 */
class ConceptBitSetTest {

    /** A nid as a store of {@code int} nids numbers its entities: one run, whatever the entity is. */
    private static long intNid(int ordinal) {
        return Integer.MIN_VALUE + 1L + ordinal;
    }

    private static long conceptNid(int elementSequence) {
        return Nid.compose64(Nid.CONCEPT_SEQUENCE_64, elementSequence);
    }

    private static ConceptBitSet setOf(ConceptIndex index, long... nids) {
        ConceptBitSet set = new ConceptBitSet(index, new BitSet());
        for (long nid : nids) {
            set.add(nid);
        }
        return set;
    }

    @Test
    @DisplayName("A 64-bit concept nid's position is its element sequence")
    void aConceptNidsPositionIsItsElementSequence() {
        ConceptIndex index = ConceptIndex.ByElementSequence.ONLY;
        assertEquals(7, index.positionOf(conceptNid(7)));
        assertEquals(conceptNid(7), index.nidAt(7));
        assertEquals(891_338, index.positionOf(conceptNid(891_338)));
        assertTrue(index.ascending(), "a greater position is a greater nid");
        assertTrue(conceptNid(8) > conceptNid(7));
    }

    @Test
    @DisplayName("A 64-bit nid that is not a concept's has no position")
    void aNidOfAnotherPatternHasNoPosition() {
        ConceptIndex index = ConceptIndex.ByElementSequence.ONLY;
        assertEquals(-1, index.positionOf(Nid.compose64(Nid.STAMP_SEQUENCE_64, 7)), "a stamp's nid");
        assertEquals(-1, index.positionOf(Nid.compose64(Nid.PATTERN_OF_PATTERNS_SEQUENCE_64, 7)), "a pattern's nid");
        assertEquals(-1, index.positionOf(intNid(7)), "an int nid");
        assertEquals(-1, index.positionOf(0), "no nid");
        assertThrows(IllegalArgumentException.class, () -> index.nidAt(0), "element sequences start at 1");
        assertFalse(setOf(index, conceptNid(7)).contains(Nid.compose64(Nid.STAMP_SEQUENCE_64, 7)),
                "a set of concepts has no stamp in it");
    }

    @Test
    @DisplayName("Int nids are given positions in the order they are first asked for")
    void intNidsAreGivenPositionsInOrderOfFirstAsking() {
        ConceptIndex index = new ConceptIndex.ByTable();
        assertEquals(0, index.positionOf(intNid(900)));
        assertEquals(1, index.positionOf(intNid(3)));
        assertEquals(0, index.positionOf(intNid(900)), "asked again, the same position");
        assertEquals(intNid(900), index.nidAt(0));
        assertEquals(intNid(3), index.nidAt(1));
        assertFalse(index.ascending(), "positions follow the order of asking, not the nids");
        assertThrows(IllegalArgumentException.class, () -> index.nidAt(2), "no nid was given position 2");
        assertThrows(IllegalArgumentException.class, () -> index.nidAt(-1));
    }

    @Test
    @DisplayName("Int nids asked for from many threads each get one position, and the table grows")
    void intNidsAskedForFromManyThreadsEachGetOnePosition() {
        ConceptIndex index = new ConceptIndex.ByTable();
        int count = 50_000;
        int[] positions = IntStream.range(0, count).parallel().map(i -> index.positionOf(intNid(i))).toArray();
        BitSet given = new BitSet(count);
        for (int position : positions) {
            given.set(position);
        }
        assertEquals(count, given.cardinality(), "every nid has a position of its own");
        assertEquals(count, given.length(), "the positions are 0 to one less than the number of nids");
        for (int i = 0; i < count; i++) {
            assertEquals(intNid(i), index.nidAt(positions[i]), "the nid at a nid's position is that nid");
            assertEquals(positions[i], index.positionOf(intNid(i)), "asked again, the same position");
        }
    }

    @Test
    @DisplayName("Combining two sets gives a new set and changes neither")
    void combiningTwoSetsChangesNeither() {
        for (ConceptIndex index : new ConceptIndex[]{ConceptIndex.ByElementSequence.ONLY, new ConceptIndex.ByTable()}) {
            boolean wide = index.ascending();
            long a = wide ? conceptNid(1) : intNid(1);
            long b = wide ? conceptNid(70) : intNid(70);
            long c = wide ? conceptNid(5_000) : intNid(5_000);
            ConceptBitSet one = setOf(index, a, b);
            ConceptBitSet other = setOf(index, b, c);

            assertEquals(Set.of(b), nids(one.and(other)), "in both");
            assertEquals(Set.of(a, b, c), nids(one.or(other)), "in either");
            assertEquals(Set.of(a), nids(one.andNot(other)), "in the first and not the second");
            assertEquals(Set.of(a, b), nids(one), "the first set is as it was");
            assertEquals(Set.of(b, c), nids(other), "the second set is as it was");

            assertEquals(Set.of(b), nids(one.select(nid -> nid == b)), "those that pass a test");
            assertEquals(2, one.size());
            assertFalse(one.isEmpty());
            assertTrue(setOf(index).isEmpty());
            assertEquals(setOf(index, b, a), one, "sets of the same concepts are equal");
            assertEquals(setOf(index, b, a).hashCode(), one.hashCode());
            assertNotEquals(other, one);
        }
    }

    @Test
    @DisplayName("Adding, removing and copying change only the set they are asked of")
    void addingAndRemovingChangeOnlyTheSetAsked() {
        ConceptIndex index = ConceptIndex.ByElementSequence.ONLY;
        ConceptBitSet set = setOf(index, conceptNid(3));
        ConceptBitSet copy = set.copy();
        assertTrue(set.add(conceptNid(9)), "a concept not yet in the set");
        assertFalse(set.add(conceptNid(9)), "a concept already in the set");
        set.remove(conceptNid(3));
        assertEquals(Set.of(conceptNid(9)), nids(set));
        assertEquals(Set.of(conceptNid(3)), nids(copy), "the copy is as it was");
        copy.addAll(set);
        assertEquals(Set.of(conceptNid(3), conceptNid(9)), nids(copy));
        assertArrayEquals(new long[]{conceptNid(3), conceptNid(9)}, copy.toArray(), "in the order of the positions");
        assertArrayEquals(copy.toArray(), copy.stream().toArray());
    }

    @Test
    @DisplayName("Sets of two knowledge bases do not combine")
    void setsOfTwoKnowledgeBasesDoNotCombine() {
        ConceptBitSet one = setOf(new ConceptIndex.ByTable(), intNid(1));
        ConceptBitSet other = setOf(new ConceptIndex.ByTable(), intNid(1));
        assertThrows(IllegalArgumentException.class, () -> one.and(other));
        assertThrows(IllegalArgumentException.class, () -> one.or(other));
        assertThrows(IllegalArgumentException.class, () -> one.andNot(other));
        assertThrows(IllegalArgumentException.class, () -> one.addAll(other));
        assertNotEquals(one, other, "the same nid in two knowledge bases is not the same concept");
    }

    private static Set<Long> nids(ConceptBitSet set) {
        Set<Long> nids = new TreeSet<>();
        set.forEach(nids::add);
        return nids;
    }
}
