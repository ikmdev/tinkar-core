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

import dev.ikm.tinkar.common.service.DiagnosticText;

import java.util.BitSet;
import java.util.function.LongConsumer;
import java.util.function.LongPredicate;
import java.util.stream.LongStream;

/**
 * A set of concepts kept as one bit for each concept, at the concept's position in a
 * {@link ConceptIndex}. A set of every concept of a knowledge base of a million concepts is 125,000
 * bytes, and the concepts two sets share, or either has, or one has and the other has not, are found
 * a machine word at a time.
 *
 * <p>The methods that combine two sets return a new set and leave both as they were. {@link #add},
 * {@link #addAll} and {@link #remove} change the set they are called on; they are for building a
 * set, and a set is not safe to change from two threads at once. A set that is no longer changed can
 * be read from any number of threads.
 */
public final class ConceptBitSet {

    private final ConceptIndex index;
    /** Read by {@link NavigationHierarchy}, which never changes the bits of a set it is given. */
    final BitSet bits;

    ConceptBitSet(ConceptIndex index, BitSet bits) {
        this.index = index;
        this.bits = bits;
    }

    /**
     * A set with no concept in it, for the running knowledge base.
     *
     * @return a new, empty set
     */
    public static ConceptBitSet empty() {
        return new ConceptBitSet(ConceptIndex.current(), new BitSet());
    }

    /**
     * A set of the concepts named.
     *
     * @param conceptNids the concepts' nids
     * @return a new set
     * @throws IllegalArgumentException if a nid cannot be a concept's
     */
    public static ConceptBitSet of(long... conceptNids) {
        ConceptBitSet set = empty();
        for (long nid : conceptNids) {
            set.add(nid);
        }
        return set;
    }

    /**
     * The index that gives this set's concepts their positions.
     *
     * @return the index
     */
    public ConceptIndex index() {
        return index;
    }

    /**
     * Adds a concept.
     *
     * @param conceptNid the concept's nid
     * @return {@code true} if the concept was not in the set
     * @throws IllegalArgumentException if the nid cannot be a concept's
     */
    public boolean add(long conceptNid) {
        int position = index.positionOf(conceptNid);
        if (position < 0) {
            throw new IllegalArgumentException("Not a concept: " + DiagnosticText.component(conceptNid));
        }
        if (bits.get(position)) {
            return false;
        }
        bits.set(position);
        return true;
    }

    /**
     * Adds every concept of another set.
     *
     * @param other the set whose concepts are added
     */
    public void addAll(ConceptBitSet other) {
        bits.or(sameIndex(other).bits);
    }

    /**
     * Takes a concept out.
     *
     * @param conceptNid the concept's nid
     */
    public void remove(long conceptNid) {
        int position = index.positionOf(conceptNid);
        if (position >= 0) {
            bits.clear(position);
        }
    }

    /**
     * Whether a concept is in the set.
     *
     * @param conceptNid a nid
     * @return {@code true} if it is a concept's and the concept is in the set
     */
    public boolean contains(long conceptNid) {
        int position = index.positionOf(conceptNid);
        return position >= 0 && bits.get(position);
    }

    /**
     * How many concepts are in the set.
     *
     * @return the number of concepts
     */
    public int size() {
        return bits.cardinality();
    }

    /**
     * Whether the set has no concept.
     *
     * @return {@code true} for a set with no concept
     */
    public boolean isEmpty() {
        return bits.isEmpty();
    }

    /**
     * The concepts in both sets.
     *
     * @param other another set
     * @return a new set
     */
    public ConceptBitSet and(ConceptBitSet other) {
        BitSet result = (BitSet) bits.clone();
        result.and(sameIndex(other).bits);
        return new ConceptBitSet(index, result);
    }

    /**
     * The concepts in either set.
     *
     * @param other another set
     * @return a new set
     */
    public ConceptBitSet or(ConceptBitSet other) {
        BitSet result = (BitSet) bits.clone();
        result.or(sameIndex(other).bits);
        return new ConceptBitSet(index, result);
    }

    /**
     * The concepts in this set that are not in another.
     *
     * @param other the set whose concepts are left out
     * @return a new set
     */
    public ConceptBitSet andNot(ConceptBitSet other) {
        BitSet result = (BitSet) bits.clone();
        result.andNot(sameIndex(other).bits);
        return new ConceptBitSet(index, result);
    }

    /**
     * The concepts of this set that pass a test.
     *
     * @param keep the test, given a concept's nid
     * @return a new set
     */
    public ConceptBitSet select(LongPredicate keep) {
        BitSet result = new BitSet(bits.length());
        for (int position = bits.nextSetBit(0); position >= 0; position = bits.nextSetBit(position + 1)) {
            if (keep.test(index.nidAt(position))) {
                result.set(position);
            }
        }
        return new ConceptBitSet(index, result);
    }

    /**
     * A copy that can be changed without changing this set.
     *
     * @return a new set of the same concepts
     */
    public ConceptBitSet copy() {
        return new ConceptBitSet(index, (BitSet) bits.clone());
    }

    /**
     * The nids of the concepts in the set, in the order of their positions.
     *
     * @return a new array
     */
    public long[] toArray() {
        long[] nids = new long[bits.cardinality()];
        int next = 0;
        for (int position = bits.nextSetBit(0); position >= 0; position = bits.nextSetBit(position + 1)) {
            nids[next++] = index.nidAt(position);
        }
        return nids;
    }

    /**
     * Gives each concept's nid to an action, in the order of the positions.
     *
     * @param action what to do with each nid
     */
    public void forEach(LongConsumer action) {
        for (int position = bits.nextSetBit(0); position >= 0; position = bits.nextSetBit(position + 1)) {
            action.accept(index.nidAt(position));
        }
    }

    /**
     * The nids of the concepts in the set, in the order of their positions.
     *
     * @return a stream over the set as it is when the stream is read
     */
    public LongStream stream() {
        return bits.stream().mapToLong(index::nidAt);
    }

    private ConceptBitSet sameIndex(ConceptBitSet other) {
        if (other.index != index) {
            throw new IllegalArgumentException("The two concept sets are of different knowledge bases");
        }
        return other;
    }

    @Override
    public boolean equals(Object object) {
        return object instanceof ConceptBitSet other && other.index == index && other.bits.equals(bits);
    }

    @Override
    public int hashCode() {
        return bits.hashCode();
    }

    @Override
    public String toString() {
        return "ConceptBitSet[" + size() + " concepts]";
    }
}
