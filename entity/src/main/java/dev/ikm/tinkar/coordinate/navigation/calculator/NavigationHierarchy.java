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

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import dev.ikm.tinkar.common.id.LongIdCollection;
import dev.ikm.tinkar.common.id.LongIdSet;
import dev.ikm.tinkar.common.id.LongIds;
import dev.ikm.tinkar.common.id.Nid;
import dev.ikm.tinkar.common.service.DiagnosticText;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.util.broadcast.Subscriber;
import dev.ikm.tinkar.coordinate.navigation.NavigationCoordinateRecord;
import dev.ikm.tinkar.coordinate.stamp.StampCoordinateRecord;
import dev.ikm.tinkar.coordinate.stamp.StateSet;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.stamp.calculator.StampCalculatorWithCache;
import dev.ikm.tinkar.entity.ConceptEntity;
import dev.ikm.tinkar.entity.Entity;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.PatternEntity;
import dev.ikm.tinkar.entity.PatternEntityVersion;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.terms.KernelConcept;
import org.eclipse.collections.api.factory.primitive.LongLists;
import org.eclipse.collections.api.factory.primitive.LongSets;
import org.eclipse.collections.api.list.primitive.ImmutableLongList;
import org.eclipse.collections.api.set.primitive.MutableLongSet;
import org.eclipse.collections.impl.map.mutable.primitive.IntObjectHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;

/**
 * The hierarchy a navigation calculator reads, held in memory: for each concept its children and
 * its parents, as the latest version of the concept's navigation semantic gives them under the
 * calculator's STAMP coordinate.
 *
 * <p>Asked of the store, a walk of the hierarchy reads one navigation semantic for each concept it
 * passes. Held in arrays, the same walk passes more than a hundred thousand concepts in a
 * millisecond. The arrays are filled by one pass over the semantics of the navigation patterns; a
 * navigation semantic lists the children and the parents of its concept, so nothing is derived.
 *
 * <p><b>When the arrays are filled.</b> Filling them reads every navigation semantic, which a
 * question about a handful of concepts does not repay. A walk therefore starts in the store, whether
 * it is from one concept ({@link NavigationCalculator#descendentsOf} and
 * {@link NavigationCalculator#ancestorsOf}) or from a set of them, and the arrays are filled once a
 * walk has passed more concepts than a limit that grows with the knowledge base. The other questions
 * about a set, which are asked of large sets, fill them at once.
 *
 * <p><b>What a hierarchy depends on.</b> One hierarchy serves every navigation calculator with the
 * same STAMP coordinate, navigation patterns and vertex statuses, whatever its languages. The same
 * STAMP coordinate has a stated and an inferred hierarchy, which is why this is kept by the
 * navigation calculator and not by the stamp calculator.
 *
 * <p><b>Changes.</b> The hierarchy listens to the entity change broadcast. A change to a concept, or
 * to a navigation semantic, has the rows of that concept read again from the store before the next
 * question is answered; when very many concepts have changed, or everything has, the arrays are
 * dropped and filled again when next needed.
 *
 * <p><b>Vertex statuses.</b> A navigation coordinate that does not show every status leaves out the
 * children and parents whose latest version has no shown status, as the calculator does when it
 * reads the store. Whether a concept is shown is found when a walk first reaches it, and remembered.
 */
public final class NavigationHierarchy {

    private static final Logger LOG = LoggerFactory.getLogger(NavigationHierarchy.class);

    private static final Cache<Key, NavigationHierarchy> HIERARCHIES =
            Caffeine.newBuilder().maximumSize(8).softValues().build();

    /** More noted changes than this, and everything is taken to have changed. */
    private static final int MOST_NOTED = 65_536;
    private static final int[] NO_ROW = new int[0];

    private record Key(StampCoordinateRecord stampCoordinate, ImmutableLongList navigationPatternNids,
                       StateSet vertexStates) {
    }

    /**
     * The knowledge base the hierarchies in memory were read from: its store, and the entity service
     * whose change broadcast they listen to. A hierarchy read from one knowledge base says nothing
     * of the next one opened by the same program, whatever the two have in common.
     */
    private record Running(WeakReference<Object> store, WeakReference<Object> entities) {
        static Running now() {
            return new Running(new WeakReference<>(PrimitiveData.get()), new WeakReference<>(EntityService.get()));
        }

        boolean still() {
            return store.get() == PrimitiveData.get() && entities.get() == EntityService.get();
        }
    }

    private static volatile Running running;

    private final Running readFrom;
    private final NavigationCalculatorWithCache reader;
    private final StampCalculatorWithCache stamps;
    private final StampCalculatorWithCache vertexStamps;
    private final long[] patternNids;
    private final boolean everyVertex;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final Set<Long> changed = ConcurrentHashMap.newKeySet();
    /** Held here because the broadcast keeps only a weak reference to it. */
    private final Subscriber<Long> changes = this::noteChange;
    private volatile Links links;
    private volatile boolean listening;
    private volatile boolean everythingChanged;
    private volatile long storeWalkLimit = -1;

    private NavigationHierarchy(Running readFrom, NavigationCalculatorWithCache reader, long[] patternNids) {
        this.readFrom = readFrom;
        this.reader = reader;
        this.stamps = reader.navigationSemanticStampCalculator();
        this.vertexStamps = reader.vertexStampCalculator();
        this.patternNids = patternNids;
        // the same test the calculator makes when it reads the store
        this.everyVertex = reader.navigationCoordinate().vertexStates() == StateSet.ACTIVE_INACTIVE_AND_WITHDRAWN;
        // The broadcast calls its subscribers in the order they subscribed. The reader's two stamp
        // calculators subscribed when the reader was made, so they have let go of a changed entity's
        // latest version before the change is noted here, and a row read again is read fresh.
        Entity.provider().addSubscriberWithWeakReference(changes);
    }

    /**
     * The hierarchy a calculator reads: one for each STAMP coordinate, set of navigation patterns and
     * set of vertex statuses.
     */
    static NavigationHierarchy of(NavigationCalculatorWithCache calculator) {
        Running from = running;
        if (from == null || !from.still()) {
            synchronized (HIERARCHIES) {
                from = running;
                if (from == null || !from.still()) {
                    reset();
                    from = Running.now();
                    running = from;
                }
            }
        }
        Running readFrom = from;
        NavigationCoordinateRecord navigation = calculator.navigationCoordinate();
        long[] patternNids = navigation.navigationPatternNids().toArray();
        Arrays.sort(patternNids);
        Key key = new Key(calculator.navigationSemanticStampCalculator().filter(), LongLists.immutable.of(patternNids),
                navigation.vertexStates());
        return HIERARCHIES.get(key, _ -> new NavigationHierarchy(readFrom, calculator, patternNids));
    }

    /** Drops every hierarchy and the concept positions: the knowledge base was stopped or replaced. */
    static void reset() {
        synchronized (HIERARCHIES) {
            running = null;
            HIERARCHIES.asMap().values().forEach(NavigationHierarchy::drop);
            HIERARCHIES.invalidateAll();
            ConceptIndex.reset();
        }
    }

    /** Whether this hierarchy is of the knowledge base that is running now. */
    boolean ofRunningKnowledgeBase() {
        return readFrom == running && readFrom.still();
    }

    // ── What a calculator asks ───────────────────────────────────────────────

    /**
     * Every concept below a concept, or above it: from the arrays when they are filled, otherwise
     * from the store, filling the arrays when the walk turns out to be a large one.
     *
     * @param conceptNid the concept the walk starts at; it is in the result only if the hierarchy
     *                   leads back to it
     * @param down       {@code true} for descendants, {@code false} for ancestors
     */
    LongIdSet reach(long conceptNid, boolean down) {
        Function<Links, LongIdSet> fromArrays = held -> {
            int start = held.index.positionOf(conceptNid);
            return start < 0 ? null : idSet(held.index, walk(held, single(start), down, false));
        };
        LongIdSet reached = read(false, fromArrays);
        if (reached != null) {
            return reached;
        }
        long[] start = {conceptNid};
        MutableLongSet found = LongSets.mutable.empty();
        if (walkStore(start, down, false, found, storeWalkLimit())) {
            return LongIds.set.of(found.toArray());
        }
        reached = read(true, fromArrays);
        if (reached != null) {
            return reached;
        }
        // not a nid the arrays have a position for: the store answers, however far the walk goes
        found.clear();
        walkStore(start, down, false, found, Long.MAX_VALUE);
        return LongIds.set.of(found.toArray());
    }

    // ── Sets of concepts ─────────────────────────────────────────────────────

    /**
     * Every concept below any concept of a set: its children, their children, and so on. A concept of
     * the set is in the result when it is below another concept of the set.
     *
     * @param concepts the concepts the walk starts at
     * @return a new set
     */
    public ConceptBitSet descendantsOf(ConceptBitSet concepts) {
        return reach(concepts, true, false);
    }

    /**
     * Every concept above any concept of a set: its parents, their parents, and so on. A concept of
     * the set is in the result when it is above another concept of the set.
     *
     * @param concepts the concepts the walk starts at
     * @return a new set
     */
    public ConceptBitSet ancestorsOf(ConceptBitSet concepts) {
        return reach(concepts, false, false);
    }

    /**
     * The children of the concepts of a set.
     *
     * @param concepts the concepts whose children are wanted
     * @return a new set
     */
    public ConceptBitSet childrenOf(ConceptBitSet concepts) {
        return reach(concepts, true, true);
    }

    /**
     * The parents of the concepts of a set.
     *
     * @param concepts the concepts whose parents are wanted
     * @return a new set
     */
    public ConceptBitSet parentsOf(ConceptBitSet concepts) {
        return reach(concepts, false, true);
    }

    /**
     * What a walk from a set of concepts reaches: from the arrays when they are filled, otherwise
     * from the store while the walk is a small one.
     */
    private ConceptBitSet reach(ConceptBitSet concepts, boolean down, boolean oneLevel) {
        Function<Links, ConceptBitSet> fromArrays =
                held -> new ConceptBitSet(held.index, walk(held, bitsOf(held, concepts), down, oneLevel));
        ConceptBitSet reached = read(false, fromArrays);
        if (reached != null) {
            return reached;
        }
        long limit = storeWalkLimit();
        if (concepts.size() <= limit) {
            MutableLongSet found = LongSets.mutable.empty();
            if (walkStore(concepts.toArray(), down, oneLevel, found, limit)) {
                ConceptIndex index = concepts.index();
                BitSet bits = new BitSet();
                found.forEach(nid -> {
                    int position = index.positionOf(nid);
                    if (position >= 0) {
                        bits.set(position);
                    }
                });
                return new ConceptBitSet(index, bits);
            }
        }
        return read(true, fromArrays);
    }

    /**
     * The concepts of a set that have a child.
     *
     * @param concepts the concepts asked about
     * @return a new set
     */
    public ConceptBitSet withChildren(ConceptBitSet concepts) {
        return read(true, held -> new ConceptBitSet(held.index, withNeighbours(held, bitsOf(held, concepts), true)));
    }

    /**
     * The concepts of a set that have a parent.
     *
     * @param concepts the concepts asked about
     * @return a new set
     */
    public ConceptBitSet withParents(ConceptBitSet concepts) {
        return read(true, held -> new ConceptBitSet(held.index, withNeighbours(held, bitsOf(held, concepts), false)));
    }

    /**
     * The concepts of a set that no other concept of the set is above: the tops of the set. A concept
     * is above another when {@link #ancestorsOf(ConceptBitSet)} of the other alone has it, which is
     * what the parents of each concept say.
     *
     * <p>Two walks answer for the whole set, however many concepts it has. Only where the hierarchy
     * has a cycle is a concept asked about by itself: a concept that the hierarchy leads back to is
     * above itself, which does not make another concept of the set stand above it.
     *
     * @param concepts the set
     * @return a new set
     */
    public ConceptBitSet withNoneAbove(ConceptBitSet concepts) {
        return read(true, held -> new ConceptBitSet(held.index, extremes(held, bitsOf(held, concepts), true)));
    }

    /**
     * The concepts of a set that no other concept of the set is below: the bottoms of the set. A
     * concept is below another when {@link #descendantsOf(ConceptBitSet)} of the other alone has it,
     * which is what the children of each concept say.
     *
     * @param concepts the set
     * @return a new set
     * @see #withNoneAbove(ConceptBitSet)
     */
    public ConceptBitSet withNoneBelow(ConceptBitSet concepts) {
        return read(true, held -> new ConceptBitSet(held.index, extremes(held, bitsOf(held, concepts), false)));
    }

    /**
     * Whether the hierarchy is held in memory now. It is not until a large walk or a question about a
     * set of concepts has filled the arrays, nor after a change too wide to apply to them.
     *
     * @return {@code true} while the arrays are filled
     */
    public boolean inMemory() {
        return links != null;
    }

    // ── The arrays ───────────────────────────────────────────────────────────

    /** The hierarchy as it was read, and the rows read again since. Changed only under the write lock. */
    private static final class Links {
        final ConceptIndex index;
        /** Concepts at positions below this have their rows in the flat arrays. */
        final int capacity;
        final int[] childOffsets;
        final int[] children;
        final int[] parentOffsets;
        final int[] parents;
        /** The concepts whose rows were read again after a change; theirs are in the two maps. */
        final BitSet patched = new BitSet();
        final IntObjectHashMap<int[]> patchedChildren = new IntObjectHashMap<>();
        final IntObjectHashMap<int[]> patchedParents = new IntObjectHashMap<>();
        /**
         * The parents relation turned round, and the children relation turned round: for each
         * concept, the concepts that name it as a parent, or as a child. Made when first asked for,
         * and again after a row is read again. Each is its offsets followed by its rows.
         */
        volatile int[][] namedAsParentBy;
        volatile int[][] namedAsChildBy;
        /** Whether a concept is shown, once asked: a bit in the first says the second has the answer. */
        final AtomicLongArray vertexKnown;
        final AtomicLongArray vertexShown;

        Links(ConceptIndex index, int capacity, int[] childOffsets, int[] children, int[] parentOffsets, int[] parents,
              int vertexWords) {
            this.index = index;
            this.capacity = capacity;
            this.childOffsets = childOffsets;
            this.children = children;
            this.parentOffsets = parentOffsets;
            this.parents = parents;
            this.vertexKnown = new AtomicLongArray(vertexWords);
            this.vertexShown = new AtomicLongArray(vertexWords);
        }
    }

    /** Rows gathered while the navigation semantics are read, by the position of their concept. */
    private static final class Rows {
        private int[][] rows = new int[1024][];
        private int size;
        private int greatest = -1;

        /** Adds a row for a concept; a second row for the same concept, of another pattern, is merged in. */
        synchronized void add(int position, int[] row) {
            if (position >= rows.length) {
                rows = Arrays.copyOf(rows, Math.max(position + 1, rows.length * 2));
            }
            rows[position] = rows[position] == null ? row : union(rows[position], row);
            size = Math.max(size, position + 1);
            for (int target : row) {
                greatest = Math.max(greatest, target);
            }
        }

        synchronized void put(int position, int[] row) {
            if (position < rows.length) {
                rows[position] = null;
            }
            add(position, row);
        }
    }

    private static int[] union(int[] one, int[] other) {
        int[] both = Arrays.copyOf(one, one.length + other.length);
        System.arraycopy(other, 0, both, one.length, other.length);
        Arrays.sort(both);
        int kept = 0;
        for (int i = 0; i < both.length; i++) {
            if (i == 0 || both[i] != both[i - 1]) {
                both[kept++] = both[i];
            }
        }
        return kept == both.length ? both : Arrays.copyOf(both, kept);
    }

    /** Reads every navigation semantic once. The caller has the write lock. */
    private Links fill() {
        long started = System.nanoTime();
        ConceptIndex index = ConceptIndex.current();
        // a change from here on is applied to the arrays after they are filled
        listening = true;
        changed.clear();
        everythingChanged = false;
        Rows childRows = new Rows();
        Rows parentRows = new Rows();
        Set<Long> withSeveral = ConcurrentHashMap.newKeySet();
        for (long patternNid : patternNids) {
            Latest<PatternEntityVersion> pattern = stamps.latest(patternNid);
            if (!pattern.isPresent()) {
                throw new IllegalStateException("No active pattern version. " + DiagnosticText.component(patternNid));
            }
            int childField = pattern.get().indexForMeaning(KernelConcept.RELATIONSHIP_DESTINATION);
            int parentField = pattern.get().indexForMeaning(KernelConcept.RELATIONSHIP_ORIGIN);
            BitSet met = new BitSet();
            EntityService.get().forEachSemanticOfPattern(patternNid, semantic -> {
                long conceptNid = semantic.referencedComponentNid();
                int position = index.positionOf(conceptNid);
                if (position < 0) {
                    return;
                }
                synchronized (met) {
                    if (met.get(position)) {
                        // more than one navigation semantic of this pattern: the calculator's rule decides
                        withSeveral.add(conceptNid);
                        return;
                    }
                    met.set(position);
                }
                Latest<SemanticEntityVersion> latest = stamps.latest(semantic);
                if (latest.isPresent()) {
                    childRows.add(position, positions(index, (LongIdCollection) latest.get().fieldValues().get(childField)));
                    parentRows.add(position, positions(index, (LongIdCollection) latest.get().fieldValues().get(parentField)));
                }
            });
        }
        for (long conceptNid : withSeveral) {
            int position = index.positionOf(conceptNid);
            childRows.put(position, positions(index, reader.unsortedUnversionedChildrenOf(conceptNid)));
            parentRows.put(position, positions(index, reader.unsortedUnversionedParentsOf(conceptNid)));
        }
        int capacity = Math.max(childRows.size, parentRows.size);
        int[] childOffsets = new int[capacity + 1];
        int[] parentOffsets = new int[capacity + 1];
        int[] children = flatten(childRows, capacity, childOffsets);
        int[] parents = flatten(parentRows, capacity, parentOffsets);
        int positions = Math.max(capacity, Math.max(childRows.greatest, parentRows.greatest) + 1);
        Links filled = new Links(index, capacity, childOffsets, children, parentOffsets, parents,
                everyVertex ? 0 : (positions >>> 6) + 1);
        LOG.info("Navigation hierarchy of {} held in memory: {} concepts, {} child links, {} parent links, {} ms",
                patternNames(), capacity, children.length, parents.length, (System.nanoTime() - started) / 1_000_000);
        return filled;
    }

    private static int[] flatten(Rows gathered, int capacity, int[] offsets) {
        int total = 0;
        for (int position = 0; position < capacity; position++) {
            offsets[position] = total;
            int[] row = position < gathered.rows.length ? gathered.rows[position] : null;
            total += row == null ? 0 : row.length;
        }
        offsets[capacity] = total;
        int[] flat = new int[total];
        for (int position = 0; position < capacity; position++) {
            int[] row = position < gathered.rows.length ? gathered.rows[position] : null;
            if (row != null) {
                System.arraycopy(row, 0, flat, offsets[position], row.length);
            }
        }
        return flat;
    }

    private static int[] positions(ConceptIndex index, LongIdCollection nids) {
        long[] listed = nids.toArray();
        int[] positions = new int[listed.length];
        int kept = 0;
        for (long nid : listed) {
            int position = index.positionOf(nid);
            if (position >= 0) {
                positions[kept++] = position;
            }
        }
        return kept == positions.length ? positions : Arrays.copyOf(positions, kept);
    }

    private String patternNames() {
        StringBuilder names = new StringBuilder();
        for (long patternNid : patternNids) {
            names.append(names.isEmpty() ? "" : ", ").append(DiagnosticText.component(patternNid));
        }
        return names.toString();
    }

    // ── Walking the arrays ───────────────────────────────────────────────────

    private static BitSet single(int position) {
        BitSet one = new BitSet(position + 1);
        one.set(position);
        return one;
    }

    private static BitSet bitsOf(Links held, ConceptBitSet concepts) {
        if (concepts.index() != held.index) {
            throw new IllegalArgumentException("The concept set is of another knowledge base than the hierarchy");
        }
        return concepts.bits;
    }

    /**
     * The concepts reached from some concepts: one level away, or any number of levels. The concepts
     * the walk starts at are not marked reached, so one of them is in the result only when the walk
     * reaches it from another, or from itself around a cycle.
     */
    private BitSet walk(Links held, BitSet starts, boolean down, boolean oneLevel) {
        int[] offsets = down ? held.childOffsets : held.parentOffsets;
        int[] flat = down ? held.children : held.parents;
        IntObjectHashMap<int[]> patchedRows = down ? held.patchedChildren : held.patchedParents;
        boolean anyPatched = !held.patched.isEmpty();
        BitSet reached = new BitSet(held.capacity);
        int[] queue = new int[Math.max(16, starts.cardinality())];
        int tail = 0;
        for (int start = starts.nextSetBit(0); start >= 0; start = starts.nextSetBit(start + 1)) {
            queue[tail++] = start;
        }
        int head = 0;
        while (head < tail) {
            int concept = queue[head++];
            int[] row;
            int from;
            int to;
            if (anyPatched && held.patched.get(concept)) {
                row = patchedRows.get(concept);
                from = 0;
                to = row == null ? 0 : row.length;
            } else if (concept < held.capacity) {
                row = flat;
                from = offsets[concept];
                to = offsets[concept + 1];
            } else {
                continue;
            }
            for (int i = from; i < to; i++) {
                int next = row[i];
                if (!reached.get(next) && shown(held, next)) {
                    reached.set(next);
                    if (!oneLevel) {
                        if (tail == queue.length) {
                            queue = Arrays.copyOf(queue, tail * 2);
                        }
                        queue[tail++] = next;
                    }
                }
            }
        }
        return reached;
    }

    /**
     * The members of a set that no other member is above, or that none is below.
     *
     * <p>A member is above another when the walk up from the other, through parents, reaches it. To
     * find for every member at once whether another is above it, the walk goes the other way: from
     * the members, to the concepts that name them as a parent, and on. So too for below, through
     * the concepts that name a member as a child. Where each concept's children and parents say the
     * same thing, that is a walk down or up; they are kept apart because a knowledge base can have a
     * link that only one side records.
     *
     * @param tops {@code true} for the members with none above
     */
    private BitSet extremes(Links held, BitSet members, boolean tops) {
        int[][] turned = turned(held, tops);
        BitSet reached = walkTurned(held, members, turned);
        BitSet extremes = (BitSet) members.clone();
        extremes.andNot(reached);
        if (extremes.cardinality() == members.cardinality()) {
            return extremes;
        }
        // Where nothing leads back to where it started, every member that was reached was reached
        // from a member that was not, which is another member, and it is ruled out.
        BitSet ruledOut = walkTurned(held, extremes, turned);
        BitSet unsettled = (BitSet) members.clone();
        unsettled.and(reached);
        unsettled.andNot(ruledOut);
        // What is left was reached only around a cycle; it is ruled out if the walk from it meets a
        // member that is not itself.
        for (int member = unsettled.nextSetBit(0); member >= 0; member = unsettled.nextSetBit(member + 1)) {
            BitSet others = walk(held, single(member), !tops, false);
            others.and(members);
            others.clear(member);
            if (others.isEmpty()) {
                extremes.set(member);
            }
        }
        return extremes;
    }

    /**
     * The concepts that a walk from one of them, up or down, would pass some start on its way: the
     * walk of {@link #walk} run backwards from where it would arrive. A walk passes only concepts
     * that are shown, and may start at one that is not; so here only a shown concept is gone on
     * from, and a concept that is not shown is reached and not gone on from.
     */
    private BitSet walkTurned(Links held, BitSet starts, int[][] turned) {
        int[] offsets = turned[0];
        int[] rows = turned[1];
        int positions = offsets.length - 1;
        BitSet reached = new BitSet(positions);
        int[] queue = new int[Math.max(16, starts.cardinality())];
        int tail = 0;
        for (int start = starts.nextSetBit(0); start >= 0; start = starts.nextSetBit(start + 1)) {
            if (start < positions && shown(held, start)) {
                queue[tail++] = start;
            }
        }
        int head = 0;
        while (head < tail) {
            int concept = queue[head++];
            for (int i = offsets[concept], to = offsets[concept + 1]; i < to; i++) {
                int next = rows[i];
                if (!reached.get(next)) {
                    reached.set(next);
                    if (shown(held, next)) {
                        if (tail == queue.length) {
                            queue = Arrays.copyOf(queue, tail * 2);
                        }
                        queue[tail++] = next;
                    }
                }
            }
        }
        return reached;
    }

    /** The parents relation turned round, for tops, or the children relation turned round. */
    private static int[][] turned(Links held, boolean parents) {
        int[][] turned = parents ? held.namedAsParentBy : held.namedAsChildBy;
        if (turned == null) {
            // two threads may each make it; they make the same thing
            turned = turn(held, parents);
            if (parents) {
                held.namedAsParentBy = turned;
            } else {
                held.namedAsChildBy = turned;
            }
        }
        return turned;
    }

    private static int[][] turn(Links held, boolean parents) {
        int[] offsets = parents ? held.parentOffsets : held.childOffsets;
        int[] flat = parents ? held.parents : held.children;
        IntObjectHashMap<int[]> patchedRows = parents ? held.patchedParents : held.patchedChildren;
        int sources = Math.max(held.capacity, held.patched.length());
        int positions = sources;
        for (int target : flat) {
            positions = Math.max(positions, target + 1);
        }
        for (int[] row : patchedRows.values()) {
            for (int target : row) {
                positions = Math.max(positions, target + 1);
            }
        }
        int[] turnedOffsets = new int[positions + 1];
        for (int source = 0; source < sources; source++) {
            int[] row = rowOf(held, source, offsets, flat, patchedRows);
            int from = row == flat ? offsets[source] : 0;
            int to = row == flat ? offsets[source + 1] : row.length;
            for (int i = from; i < to; i++) {
                turnedOffsets[row[i] + 1]++;
            }
        }
        for (int position = 0; position < positions; position++) {
            turnedOffsets[position + 1] += turnedOffsets[position];
        }
        int[] turnedRows = new int[turnedOffsets[positions]];
        int[] next = Arrays.copyOf(turnedOffsets, positions);
        for (int source = 0; source < sources; source++) {
            int[] row = rowOf(held, source, offsets, flat, patchedRows);
            int from = row == flat ? offsets[source] : 0;
            int to = row == flat ? offsets[source + 1] : row.length;
            for (int i = from; i < to; i++) {
                turnedRows[next[row[i]]++] = source;
            }
        }
        return new int[][] {turnedOffsets, turnedRows};
    }

    /** The array a concept's row is in: its own when the row was read again, otherwise the flat one. */
    private static int[] rowOf(Links held, int concept, int[] offsets, int[] flat, IntObjectHashMap<int[]> patchedRows) {
        if (held.patched.get(concept)) {
            int[] row = patchedRows.get(concept);
            return row == null ? NO_ROW : row;
        }
        return concept < held.capacity ? flat : NO_ROW;
    }

    private BitSet withNeighbours(Links held, BitSet concepts, boolean down) {
        int[] offsets = down ? held.childOffsets : held.parentOffsets;
        int[] flat = down ? held.children : held.parents;
        IntObjectHashMap<int[]> patchedRows = down ? held.patchedChildren : held.patchedParents;
        BitSet with = new BitSet(concepts.length());
        for (int concept = concepts.nextSetBit(0); concept >= 0; concept = concepts.nextSetBit(concept + 1)) {
            int[] row;
            int from;
            int to;
            if (held.patched.get(concept)) {
                row = patchedRows.get(concept);
                from = 0;
                to = row == null ? 0 : row.length;
            } else if (concept < held.capacity) {
                row = flat;
                from = offsets[concept];
                to = offsets[concept + 1];
            } else {
                continue;
            }
            for (int i = from; i < to; i++) {
                if (shown(held, row[i])) {
                    with.set(concept);
                    break;
                }
            }
        }
        return with;
    }

    /** Whether the navigation coordinate shows a concept: its latest version has a shown status. */
    private boolean shown(Links held, int position) {
        if (everyVertex) {
            return true;
        }
        int word = position >>> 6;
        long bit = 1L << position;
        boolean remembered = word < held.vertexKnown.length();
        if (remembered && (held.vertexKnown.get(word) & bit) != 0) {
            return (held.vertexShown.get(word) & bit) != 0;
        }
        // not through the calculator's cache of latest versions, which a walk of a large hierarchy would empty
        boolean shown = vertexStamps.latestNoCache(held.index.nidAt(position)).isPresent();
        if (remembered) {
            if (shown) {
                held.vertexShown.getAndUpdate(word, bits -> bits | bit);
            } else {
                held.vertexShown.getAndUpdate(word, bits -> bits & ~bit);
            }
            held.vertexKnown.getAndUpdate(word, bits -> bits | bit);
        }
        return shown;
    }

    private static LongIdSet idSet(ConceptIndex index, BitSet reached) {
        long[] nids = new long[reached.cardinality()];
        int next = 0;
        for (int position = reached.nextSetBit(0); position >= 0; position = reached.nextSetBit(position + 1)) {
            nids[next++] = index.nidAt(position);
        }
        return index.ascending() ? LongIds.set.ofAlreadySorted(nids) : LongIds.set.of(nids);
    }

    // ── Walking the store ────────────────────────────────────────────────────

    /**
     * Walks the hierarchy in the store, as the calculator reads it one concept at a time.
     *
     * @param starts   the concepts the walk starts at; one is found only when the walk reaches it
     * @param oneLevel whether the walk stops at the children, or the parents, of the starts
     * @return {@code false} if the walk read more concepts than the limit and was given up
     */
    private boolean walkStore(long[] starts, boolean down, boolean oneLevel, MutableLongSet found, long limit) {
        long[] toExpand = Arrays.copyOf(starts, Math.max(16, starts.length));
        int waiting = starts.length;
        long expanded = 0;
        while (waiting > 0) {
            if (++expanded > limit) {
                return false;
            }
            long conceptNid = toExpand[--waiting];
            long[] next = (down ? reader.unsortedChildrenOf(conceptNid) : reader.unsortedParentsOf(conceptNid)).toArray();
            for (long nid : next) {
                if (found.add(nid) && !oneLevel) {
                    if (waiting == toExpand.length) {
                        toExpand = Arrays.copyOf(toExpand, waiting * 2);
                    }
                    toExpand[waiting++] = nid;
                }
            }
        }
        return true;
    }

    /**
     * How many concepts a walk may read from the store before the arrays are filled instead. Reading
     * one concept's navigation semantic through the calculator costs some tens of times what reading
     * it in the pass does, so the pass is worth its cost once a walk has read a small part of them.
     */
    private long storeWalkLimit() {
        long limit = storeWalkLimit;
        if (limit < 0) {
            limit = Math.max(256, EntityService.get().countConcepts() / 512);
            storeWalkLimit = limit;
        }
        return limit;
    }

    // ── Keeping the arrays true ──────────────────────────────────────────────

    /**
     * Answers a question from the arrays, as they stand once every noted change is applied.
     *
     * @param fill whether to fill the arrays when they are not filled
     * @return the answer, or {@code null} when the arrays are not filled and were not to be
     */
    private <T> T read(boolean fill, Function<Links, T> question) {
        while (true) {
            if (links != null && (everythingChanged || !changed.isEmpty())) {
                lock.writeLock().lock();
                try {
                    applyChanges();
                } finally {
                    lock.writeLock().unlock();
                }
            }
            lock.readLock().lock();
            try {
                Links held = links;
                if (held != null) {
                    return question.apply(held);
                }
            } finally {
                lock.readLock().unlock();
            }
            if (!fill) {
                return null;
            }
            lock.writeLock().lock();
            try {
                if (links == null) {
                    links = fill();
                }
            } finally {
                lock.writeLock().unlock();
            }
        }
    }

    /** Reads again the rows of each concept noted as changed. The caller has the write lock. */
    private void applyChanges() {
        Links held = links;
        if (held == null) {
            return;
        }
        int most = Math.max(1024, held.capacity / 64);
        if (everythingChanged || changed.size() > most) {
            drop();
            return;
        }
        for (Iterator<Long> each = changed.iterator(); each.hasNext(); ) {
            long conceptNid = each.next();
            // out of the set before its rows are read: a change that comes during the read is noted again
            each.remove();
            readAgain(held, conceptNid);
        }
        if (held.patched.cardinality() > most) {
            drop();
        }
    }

    private void readAgain(Links held, long conceptNid) {
        int position = held.index.positionOf(conceptNid);
        if (position < 0) {
            return;
        }
        int word = position >>> 6;
        if (word < held.vertexKnown.length()) {
            long bit = 1L << position;
            held.vertexKnown.getAndUpdate(word, bits -> bits & ~bit);
        }
        int[] children = positions(held.index, reader.unsortedUnversionedChildrenOf(conceptNid));
        int[] parents = positions(held.index, reader.unsortedUnversionedParentsOf(conceptNid));
        if (!held.patched.get(position) && sameRow(held.childOffsets, held.children, held.capacity, position, children)
                && sameRow(held.parentOffsets, held.parents, held.capacity, position, parents)) {
            return;
        }
        held.patched.set(position);
        held.patchedChildren.put(position, children);
        held.patchedParents.put(position, parents);
        held.namedAsParentBy = null;
        held.namedAsChildBy = null;
    }

    private static boolean sameRow(int[] offsets, int[] flat, int capacity, int position, int[] row) {
        int[] held = position < capacity ? Arrays.copyOfRange(flat, offsets[position], offsets[position + 1]) : NO_ROW;
        if (held.length != row.length) {
            return false;
        }
        int[] sorted = row.clone();
        Arrays.sort(held);
        Arrays.sort(sorted);
        return Arrays.equals(held, sorted);
    }

    /** Lets the arrays go; they are filled again when next needed. */
    private void drop() {
        lock.writeLock().lock();
        try {
            links = null;
            listening = false;
            changed.clear();
            everythingChanged = false;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** One entity changed, or with the none sentinel everything did. Called on the writer's thread. */
    private void noteChange(Long changedNid) {
        if (!listening) {
            return;
        }
        try {
            long nid = changedNid;
            if (Nid.isNone(nid)) {
                everythingChanged = true;
            } else if (Nid.isValid64(nid)) {
                int patternHalf = Nid.patternSequence64(nid);
                if (patternHalf == Nid.CONCEPT_SEQUENCE_64) {
                    noteConcept(nid);
                } else if (patternHalf == Nid.PATTERN_OF_PATTERNS_SEQUENCE_64) {
                    if (isNavigationPattern(nid)) {
                        everythingChanged = true;
                    }
                } else if (isNavigationPattern(Nid.compose64(Nid.PATTERN_OF_PATTERNS_SEQUENCE_64, patternHalf))) {
                    noteSemantic(nid);
                }
            } else {
                // an int nid does not say what it names
                switch (EntityHandle.get(nid).entity().orElse(null)) {
                    case ConceptEntity<?> concept -> noteConcept(concept.nid());
                    case SemanticEntity<?> semantic when isNavigationPattern(semantic.patternNid()) ->
                            noteConcept(semantic.referencedComponentNid());
                    case PatternEntity<?> pattern when isNavigationPattern(pattern.nid()) -> everythingChanged = true;
                    case null, default -> {
                    }
                }
            }
        } catch (RuntimeException e) {
            // the broadcast drops a subscriber that throws
            everythingChanged = true;
        }
    }

    private void noteSemantic(long semanticNid) {
        if (EntityHandle.get(semanticNid).entity().orElse(null) instanceof SemanticEntity<?> semantic) {
            noteConcept(semantic.referencedComponentNid());
        } else {
            everythingChanged = true;
        }
    }

    private void noteConcept(long conceptNid) {
        if (changed.size() >= MOST_NOTED) {
            everythingChanged = true;
        } else {
            changed.add(conceptNid);
        }
    }

    private boolean isNavigationPattern(long nid) {
        for (long patternNid : patternNids) {
            if (patternNid == nid) {
                return true;
            }
        }
        return false;
    }
}
