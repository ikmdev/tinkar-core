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
import dev.ikm.tinkar.terms.KernelConcept;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The position of each concept in a {@link ConceptBitSet}: a small, dense number for a concept's
 * nid, the same under every view of the knowledge base.
 *
 * <p>A store of 64-bit nids needs no table. A concept's nid there has the concept pattern in its
 * upper half and the concept's element sequence in its lower half, and the sequences run from 1
 * without gaps, so the sequence is the position. A store of {@code int} nids numbers every entity
 * in one run, concepts among semantics; there a position is given to a concept the first time it
 * is asked for, and kept in a table.
 *
 * <p>Because a position does not depend on a view, the concept sets of two views combine bit by
 * bit: what one view has and the other has not is one pass over two arrays.
 */
public abstract sealed class ConceptIndex {

    private static volatile ConceptIndex current;

    private ConceptIndex() {
    }

    /**
     * The positions of the concepts of the running knowledge base.
     *
     * @return the index, the same one until the knowledge base is stopped
     */
    public static ConceptIndex current() {
        ConceptIndex index = current;
        if (index == null) {
            synchronized (ConceptIndex.class) {
                index = current;
                if (index == null) {
                    index = Nid.isValid64(KernelConcept.ROOT_VERTEX.nid()) ? ByElementSequence.ONLY : new ByTable();
                    current = index;
                }
            }
        }
        return index;
    }

    /** Forgets the index: the knowledge base was stopped or replaced, and its nids with it. */
    static void reset() {
        current = null;
    }

    /**
     * The position of a concept.
     *
     * @param conceptNid a concept's nid
     * @return its position, zero or more; or -1 when the nid cannot be a concept's, which only a
     * store of 64-bit nids can tell from the nid alone
     */
    public abstract int positionOf(long conceptNid);

    /**
     * The concept at a position.
     *
     * @param position a position {@link #positionOf(long)} returned
     * @return the concept's nid
     * @throws IllegalArgumentException if no concept has the position
     */
    public abstract long nidAt(int position);

    /**
     * Whether a concept with a greater position has a greater nid, so that nids taken in the order
     * of their positions are sorted.
     *
     * @return {@code true} when positions and nids are in the same order
     */
    public abstract boolean ascending();

    /** Positions in a store of 64-bit nids: the element sequence of a nid of the concept pattern. */
    static final class ByElementSequence extends ConceptIndex {
        /** The one index of its kind: a position is worked out from the nid, so there is nothing to forget. */
        static final ByElementSequence ONLY = new ByElementSequence();

        @Override
        public boolean ascending() {
            return true;
        }

        @Override
        public int positionOf(long conceptNid) {
            return Nid.patternSequence64(conceptNid) == Nid.CONCEPT_SEQUENCE_64 && Nid.isValid64(conceptNid)
                    ? Nid.elementSequence64(conceptNid) : -1;
        }

        @Override
        public long nidAt(int position) {
            if (position < 1) {
                throw new IllegalArgumentException("No concept has position " + position);
            }
            return Nid.compose64(Nid.CONCEPT_SEQUENCE_64, position);
        }
    }

    /** Positions in a store of {@code int} nids: given out in the order concepts are first asked for. */
    static final class ByTable extends ConceptIndex {
        private final ConcurrentHashMap<Long, Integer> positions = new ConcurrentHashMap<>();
        private volatile long[] nids = new long[1024];
        private volatile int assigned;

        @Override
        public boolean ascending() {
            return false;
        }

        @Override
        public int positionOf(long conceptNid) {
            Integer position = positions.get(conceptNid);
            return position != null ? position : assign(conceptNid);
        }

        private synchronized int assign(long conceptNid) {
            Integer position = positions.get(conceptNid);
            if (position != null) {
                return position;
            }
            int next = assigned;
            long[] table = nids;
            if (next == table.length) {
                table = Arrays.copyOf(table, table.length * 2);
            }
            // the nid is in the array, and the array published, before the map answers with its position
            table[next] = conceptNid;
            nids = table;
            assigned = next + 1;
            positions.put(conceptNid, next);
            return next;
        }

        @Override
        public long nidAt(int position) {
            if (position < 0 || position >= assigned) {
                throw new IllegalArgumentException("No concept has position " + position);
            }
            return nids[position];
        }
    }
}
