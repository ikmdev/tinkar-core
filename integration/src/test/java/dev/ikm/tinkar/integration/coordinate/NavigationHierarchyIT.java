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

import dev.ikm.tinkar.common.id.LongIdCollection;
import dev.ikm.tinkar.common.id.LongIds;
import dev.ikm.tinkar.common.service.PluggableService;
import dev.ikm.tinkar.common.service.TrackingCallable;
import dev.ikm.tinkar.coordinate.Calculators;
import dev.ikm.tinkar.coordinate.Coordinates;
import dev.ikm.tinkar.coordinate.language.LanguageCoordinateRecord;
import dev.ikm.tinkar.coordinate.navigation.NavigationCoordinateRecord;
import dev.ikm.tinkar.coordinate.navigation.calculator.ConceptBitSet;
import dev.ikm.tinkar.coordinate.navigation.calculator.NavigationCalculator;
import dev.ikm.tinkar.coordinate.navigation.calculator.NavigationCalculatorWithCache;
import dev.ikm.tinkar.coordinate.navigation.calculator.NavigationHierarchy;
import dev.ikm.tinkar.coordinate.stamp.StateSet;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.stamp.calculator.StampCalculator;
import dev.ikm.tinkar.coordinate.view.ViewCoordinateRecord;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculator;
import dev.ikm.tinkar.entity.ConceptRecord;
import dev.ikm.tinkar.entity.ConceptVersionRecord;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.PatternEntityVersion;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.SemanticRecord;
import dev.ikm.tinkar.entity.StampEntity;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiom;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpressionBuilder;
import dev.ikm.tinkar.entity.transaction.Transaction;
import dev.ikm.tinkar.fixtures.TestConstants;
import dev.ikm.tinkar.integration.helper.DataStore;
import dev.ikm.tinkar.integration.helper.TestHelper;
import dev.ikm.tinkar.reasoner.service.ReasonerService;
import dev.ikm.tinkar.terms.ConceptFacade;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import dev.ikm.tinkar.terms.State;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A navigation calculator's hierarchy, held in memory, answers what the store answers.
 *
 * <p>The store's answer is worked out here the way the calculator worked before it had a hierarchy
 * in memory: one read of a concept's navigation semantic for each concept a walk passes. Every
 * answer from memory is compared with it, for every concept of the reasoned starter set, under
 * stated and inferred navigation, both together, each choice of vertex statuses, and again after
 * the knowledge base is changed underneath the hierarchy.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class NavigationHierarchyIT {

    private static final ConceptFacade EDITED = KernelConcept.ENGLISH_LANGUAGE;
    private static final ConceptFacade PARENT = KernelConcept.LANGUAGE;
    private static final ConceptFacade ADDED_PARENT = KernelConcept.DESCRIPTION_TYPE;

    private long[] concepts;

    @BeforeAll
    void startStore() {
        TestHelper.startDataBase(DataStore.EPHEMERAL_STORE);
        TestHelper.loadDataFile(TestConstants.PB_STARTER_DATA_REASONED);
        concepts = everyConcept();
    }

    @AfterAll
    void stopStore() {
        TestHelper.stopDatabase();
    }

    // ── The calculators compared ─────────────────────────────────────────────

    private static ImmutableList<LanguageCoordinateRecord> languages() {
        return Lists.immutable.of(Coordinates.Language.UsEnglishRegularName());
    }

    /** Stated navigation whose STAMP coordinate allows active versions only. No other test fills it first. */
    private static NavigationCalculator statedActive() {
        return Calculators.Navigation.stated(Coordinates.Stamp.DevelopmentLatestActiveOnly(), languages());
    }

    private static NavigationCalculator navigation(StateSet vertexStates, long... patternNids) {
        return NavigationCalculatorWithCache.getCalculator(Coordinates.Stamp.DevelopmentLatest(), languages(),
                NavigationCoordinateRecord.make(LongIds.set.of(patternNids), vertexStates, false, LongIds.list.empty()));
    }

    private static NavigationCalculator activeVerticesOnly() {
        return navigation(StateSet.ACTIVE, KernelPattern.STATED_NAVIGATION_PATTERN.nid());
    }

    private static NavigationCalculator everyStatus() {
        return navigation(StateSet.ACTIVE_INACTIVE_AND_WITHDRAWN, KernelPattern.STATED_NAVIGATION_PATTERN.nid());
    }

    private static Map<String, NavigationCalculator> calculators() {
        Map<String, NavigationCalculator> calculators = new LinkedHashMap<>();
        calculators.put("stated navigation, active versions", statedActive());
        calculators.put("inferred navigation, active versions",
                Calculators.Navigation.inferred(Coordinates.Stamp.DevelopmentLatestActiveOnly(), languages()));
        calculators.put("the default view", Calculators.View.Default());
        calculators.put("stated and inferred navigation together", navigation(StateSet.ACTIVE_AND_INACTIVE,
                KernelPattern.STATED_NAVIGATION_PATTERN.nid(), KernelPattern.INFERRED_NAVIGATION_PATTERN.nid()));
        calculators.put("vertices of every status", everyStatus());
        calculators.put("active vertices only", activeVerticesOnly());
        return calculators;
    }

    // ── Tests ────────────────────────────────────────────────────────────────

    @Test
    @Order(1)
    @DisplayName("A small walk is answered from the store; a large one puts the hierarchy in memory")
    void aSmallWalkStaysInTheStoreAndALargeOneFillsMemory() {
        NavigationCalculator stated = statedActive();
        NavigationHierarchy hierarchy = stated.hierarchy();
        assertFalse(hierarchy.inMemory(), "nothing has asked for the hierarchy yet");

        Set<Long> belowLanguage = storeWalk(stated, PARENT.nid(), true);
        assertTrue(belowLanguage.contains(EDITED.nid()), "precondition: " + EDITED + " is below " + PARENT);
        assertEquals(belowLanguage, asSet(stated.descendentsOf(PARENT.nid())), "the descendants of " + PARENT);
        assertEquals(storeWalk(stated, EDITED.nid(), false), asSet(stated.ancestorsOf(EDITED.nid())),
                "the ancestors of " + EDITED);
        ConceptBitSet two = ConceptBitSet.of(PARENT.nid(), ADDED_PARENT.nid());
        Set<Long> belowTwo = storeWalk(stated, PARENT.nid(), true);
        belowTwo.addAll(storeWalk(stated, ADDED_PARENT.nid(), true));
        assertEquals(belowTwo, asSet(hierarchy.descendantsOf(two)), "the descendants of a set of two");
        Set<Long> childrenOfTwo = asSet(stated.unsortedChildrenOf(PARENT.nid()));
        childrenOfTwo.addAll(asSet(stated.unsortedChildrenOf(ADDED_PARENT.nid())));
        assertEquals(childrenOfTwo, asSet(hierarchy.childrenOf(two)), "the children of a set of two");
        assertEquals(storeWalk(stated, EDITED.nid(), false), asSet(hierarchy.ancestorsOf(ConceptBitSet.of(EDITED.nid()))),
                "the ancestors of a set of one");
        assertEquals(asSet(stated.unsortedParentsOf(EDITED.nid())), asSet(hierarchy.parentsOf(ConceptBitSet.of(EDITED.nid()))),
                "the parents of a set of one");
        assertFalse(hierarchy.inMemory(), "walks of a few concepts read the store and leave it at that");

        long root = KernelConcept.ROOT_VERTEX.nid();
        Set<Long> belowRoot = storeWalk(stated, root, true);
        assertTrue(belowRoot.size() > 512, "precondition: a walk from the root passes more concepts than a walk "
                + "may read from the store before the hierarchy is read into memory: " + belowRoot.size());
        assertEquals(belowRoot, asSet(stated.descendentsOf(root)), "the descendants of the root");
        assertTrue(hierarchy.inMemory(), "the walk from the root read the hierarchy into memory");
        assertEquals(belowLanguage, asSet(stated.descendentsOf(PARENT.nid())),
                "the descendants of " + PARENT + ", from memory");
    }

    @Test
    @Order(2)
    @DisplayName("Descendants, ancestors and kinds from memory are the store's, for every concept")
    void everyConceptsDescendantsAndAncestorsAreTheStores() {
        calculators().forEach((name, calculator) -> {
            inMemory(calculator);
            compareEveryConcept(name, calculator);
            long probe = PARENT.nid();
            Set<Long> kinds = storeWalk(calculator, probe, true);
            kinds.add(probe);
            assertEquals(kinds, asSet(calculator.kindOf(probe)), name + ": the kinds of " + PARENT);
        });
    }

    @Test
    @Order(3)
    @DisplayName("A walk from a set of concepts reaches what the walks from its members reach")
    void aWalkFromASetIsTheUnionOfTheWalksFromItsMembers() {
        calculators().forEach((name, calculator) -> {
            NavigationHierarchy hierarchy = calculator.hierarchy();
            for (ConceptBitSet set : sampleSets(calculator)) {
                Set<Long> below = new TreeSet<>();
                Set<Long> above = new TreeSet<>();
                Set<Long> children = new TreeSet<>();
                Set<Long> parents = new TreeSet<>();
                Set<Long> withChildren = new TreeSet<>();
                Set<Long> withParents = new TreeSet<>();
                set.forEach(nid -> {
                    below.addAll(storeWalk(calculator, nid, true));
                    above.addAll(storeWalk(calculator, nid, false));
                    Set<Long> childrenOfOne = asSet(calculator.unsortedChildrenOf(nid));
                    Set<Long> parentsOfOne = asSet(calculator.unsortedParentsOf(nid));
                    children.addAll(childrenOfOne);
                    parents.addAll(parentsOfOne);
                    if (!childrenOfOne.isEmpty()) {
                        withChildren.add(nid);
                    }
                    if (!parentsOfOne.isEmpty()) {
                        withParents.add(nid);
                    }
                });
                String of = name + ", a set of " + set.size() + ": ";
                assertEquals(below, asSet(hierarchy.descendantsOf(set)), of + "descendants");
                assertEquals(above, asSet(hierarchy.ancestorsOf(set)), of + "ancestors");
                assertEquals(children, asSet(hierarchy.childrenOf(set)), of + "children");
                assertEquals(parents, asSet(hierarchy.parentsOf(set)), of + "parents");
                assertEquals(withChildren, asSet(hierarchy.withChildren(set)), of + "members with a child");
                assertEquals(withParents, asSet(hierarchy.withParents(set)), of + "members with a parent");
                compareTopsAndBottoms(of, calculator, set);
            }
        });
    }

    @Test
    @Order(4)
    @DisplayName("A navigation semantic written again is read again, without reading the hierarchy afresh")
    void aNavigationSemanticWrittenAgainIsReadAgain() {
        NavigationCalculator stated = statedActive();
        NavigationHierarchy hierarchy = inMemory(stated);
        long parent = ADDED_PARENT.nid();
        long child = EDITED.nid();
        assertFalse(asSet(stated.descendentsOf(parent)).contains(child),
                "precondition: " + EDITED + " is not below " + ADDED_PARENT);

        long pattern = KernelPattern.STATED_NAVIGATION_PATTERN.nid();
        Transaction transaction = Transaction.make("Add a child to a navigation semantic");
        StampEntity<?> stamp = stamp(transaction, State.ACTIVE);
        writeLink(transaction, stamp, stated, pattern, parent, KernelConcept.RELATIONSHIP_DESTINATION, child);
        writeLink(transaction, stamp, stated, pattern, child, KernelConcept.RELATIONSHIP_ORIGIN, parent);
        transaction.commit();

        assertTrue(asSet(stated.descendentsOf(parent)).contains(child), EDITED + " is below " + ADDED_PARENT + " now");
        assertTrue(asSet(stated.ancestorsOf(child)).contains(parent), ADDED_PARENT + " is above " + EDITED + " now");
        assertTrue(hierarchy.inMemory(), "two changed concepts are read again; the hierarchy stays in memory");
        compareEveryConcept("stated navigation after a link was added", stated);
    }

    @Test
    @Order(5)
    @DisplayName("A retired concept leaves the hierarchy of a navigation coordinate that shows active concepts only")
    void aRetiredConceptLeavesTheHierarchyOfActiveVertices() {
        NavigationCalculator active = activeVerticesOnly();
        NavigationCalculator every = everyStatus();
        inMemory(active);
        inMemory(every);
        long retired = EDITED.nid();
        long parent = PARENT.nid();
        // a walk from the root asks, and remembers, whether each concept is shown
        assertTrue(asSet(active.descendentsOf(KernelConcept.ROOT_VERTEX.nid())).contains(retired),
                "precondition: " + EDITED + " is shown while it is active");

        Transaction transaction = Transaction.make("Retire a concept");
        StampEntity<?> stamp = stamp(transaction, State.INACTIVE);
        ConceptRecord concept = (ConceptRecord) EntityHandle.get(retired).expectConcept();
        ConceptRecord updated = concept.with(new ConceptVersionRecord(concept, stamp.nid())).build();
        transaction.addComponent(updated);
        EntityService.get().putEntity(updated);
        transaction.commit();

        assertFalse(asSet(active.descendentsOf(parent)).contains(retired),
                "the retired concept is not shown among active vertices");
        assertTrue(asSet(every.descendentsOf(parent)).contains(retired),
                "the retired concept is still shown among vertices of every status");
        assertTrue(active.hierarchy().inMemory(), "one changed concept is read again; the hierarchy stays in memory");
        compareEveryConcept("active vertices only, after a concept was retired", active);
        compareEveryConcept("vertices of every status, after a concept was retired", every);
        // a concept that is not shown is above none and below none, and may still be in a set
        for (ConceptBitSet set : sampleSets(active)) {
            compareTopsAndBottoms("active vertices only, a retired concept, a set of " + set.size() + ": ", active, set);
        }
        compareTopsAndBottoms("active vertices only, a retired concept and its parent: ", active,
                ConceptBitSet.of(parent, retired));
    }

    @Test
    @Order(6)
    @DisplayName("What the reasoner writes is read again")
    void whatTheReasonerWritesIsReadAgain() throws Exception {
        ViewCalculator view = Calculators.View.Default();
        inMemory(view);
        long moved = KernelConcept.IRISH_LANGUAGE.nid();
        long newParent = ADDED_PARENT.nid();
        assertFalse(asSet(view.ancestorsOf(moved)).contains(newParent),
                "precondition: " + KernelConcept.IRISH_LANGUAGE + " is not inferred below " + ADDED_PARENT);

        stateDefinition(view, KernelConcept.IRISH_LANGUAGE, parents(PARENT, ADDED_PARENT));
        classify();

        assertTrue(asSet(view.ancestorsOf(moved)).contains(newParent),
                ADDED_PARENT + " is inferred above " + KernelConcept.IRISH_LANGUAGE + " now");
        assertTrue(asSet(view.descendentsOf(newParent)).contains(moved),
                KernelConcept.IRISH_LANGUAGE + " is inferred below " + ADDED_PARENT + " now");
        inMemory(view);
        compareEveryConcept("the default view after the reasoner ran", view);
    }

    @Test
    @Order(7)
    @DisplayName("When everything changed, the hierarchy in memory is let go and read again when needed")
    void whenEverythingChangedTheHierarchyIsLetGo() {
        NavigationCalculator stated = statedActive();
        NavigationHierarchy hierarchy = inMemory(stated);

        // the end of a load tells every listener that everything changed
        EntityService.get().beginLoadPhase();
        EntityService.get().endLoadPhase();

        assertEquals(storeWalk(stated, PARENT.nid(), true), asSet(stated.descendentsOf(PARENT.nid())),
                "the descendants of " + PARENT);
        assertFalse(hierarchy.inMemory(), "the hierarchy was let go, and a small walk does not read it again");
        inMemory(stated);
        compareEveryConcept("stated navigation, read again after everything changed", stated);
    }

    @Test
    @Order(8)
    @DisplayName("A set of concepts takes no other kind of component")
    void aSetOfConceptsTakesNoOtherKindOfComponent() {
        long pattern = KernelPattern.STATED_NAVIGATION_PATTERN.nid();
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, () -> ConceptBitSet.of(pattern));
        assertTrue(refused.getMessage().contains("Stated Navigation Pattern"),
                "the message names the component refused: " + refused.getMessage());
        assertFalse(ConceptBitSet.of(PARENT.nid()).contains(pattern), "a set of concepts has no pattern in it");
    }

    @Test
    @Order(9)
    @DisplayName("Around a cycle a concept is below itself, which is not another concept above it")
    void aroundACycleAConceptIsBelowItself() {
        NavigationCalculator every = everyStatus();
        NavigationHierarchy hierarchy = inMemory(every);
        long language = PARENT.nid();
        long english = EDITED.nid();
        assertTrue(asSet(every.descendentsOf(language)).contains(english), "precondition: " + EDITED + " is below " + PARENT);

        // English Language becomes a parent of Language, which is already a parent of it
        long pattern = KernelPattern.STATED_NAVIGATION_PATTERN.nid();
        Transaction transaction = Transaction.make("Make a cycle in the stated navigation");
        StampEntity<?> stamp = stamp(transaction, State.ACTIVE);
        writeLink(transaction, stamp, every, pattern, english, KernelConcept.RELATIONSHIP_DESTINATION, language);
        writeLink(transaction, stamp, every, pattern, language, KernelConcept.RELATIONSHIP_ORIGIN, english);
        transaction.commit();

        assertTrue(asSet(every.descendentsOf(language)).contains(language), PARENT + " is below itself");
        assertTrue(asSet(every.ancestorsOf(english)).contains(english), EDITED + " is above itself");
        compareEveryConcept("vertices of every status, with a cycle", every);

        assertEquals(Set.of(language), asSet(hierarchy.withNoneAbove(ConceptBitSet.of(language))),
                "alone in its set, a concept on a cycle has no other concept of the set above it");
        assertEquals(Set.of(language), asSet(hierarchy.withNoneBelow(ConceptBitSet.of(language))),
                "nor another below it");
        assertEquals(Set.of(), asSet(hierarchy.withNoneAbove(ConceptBitSet.of(language, english))),
                "each of two concepts on a cycle is above the other");
        assertEquals(Set.of(), asSet(hierarchy.withNoneBelow(ConceptBitSet.of(language, english))),
                "and below the other");
        long root = KernelConcept.ROOT_VERTEX.nid();
        assertEquals(Set.of(root), asSet(hierarchy.withNoneAbove(ConceptBitSet.of(root, language, english))),
                "a concept above the cycle is above every concept on it");
        for (ConceptBitSet set : sampleSets(every)) {
            compareTopsAndBottoms("with a cycle, a set of " + set.size() + ": ", every, set);
        }
    }

    @Test
    @Order(10)
    @DisplayName("Where only one side records a link, above is what the parents say and below what the children say")
    void aLinkOneSideRecordsIsAboveOrBelowAsThatSideSays() {
        NavigationCalculator every = everyStatus();
        NavigationHierarchy hierarchy = inMemory(every);
        // two concepts with nothing below them, neither above the other
        long parent = KernelConcept.CZECH_LANGUAGE.nid();
        long child = KernelConcept.IRISH_LANGUAGE.nid();
        assertFalse(asSet(every.descendentsOf(parent)).contains(child),
                "precondition: " + KernelConcept.IRISH_LANGUAGE + " is not below " + KernelConcept.CZECH_LANGUAGE);
        assertFalse(asSet(every.ancestorsOf(parent)).contains(child),
                "precondition: " + KernelConcept.IRISH_LANGUAGE + " is not above " + KernelConcept.CZECH_LANGUAGE);

        // the parent names the child; the child does not name the parent
        Transaction transaction = Transaction.make("A link only the parent records");
        StampEntity<?> stamp = stamp(transaction, State.ACTIVE);
        writeLink(transaction, stamp, every, KernelPattern.STATED_NAVIGATION_PATTERN.nid(), parent,
                KernelConcept.RELATIONSHIP_DESTINATION, child);
        transaction.commit();

        assertTrue(asSet(every.descendentsOf(parent)).contains(child), "the children say the child is below");
        assertFalse(asSet(every.ancestorsOf(child)).contains(parent), "the parents do not say the parent is above");
        ConceptBitSet both = ConceptBitSet.of(parent, child);
        assertEquals(Set.of(parent, child), asSet(hierarchy.withNoneAbove(both)),
                "neither has the other among its ancestors");
        assertEquals(Set.of(child), asSet(hierarchy.withNoneBelow(both)),
                "the parent has the child among its descendants");
        compareEveryConcept("vertices of every status, with a link one side records", every);
        for (ConceptBitSet set : sampleSets(every)) {
            compareTopsAndBottoms("with a link one side records, a set of " + set.size() + ": ", every, set);
        }
    }

    // ── The store's answer ───────────────────────────────────────────────────

    /**
     * Every concept below a concept, or above it, found by reading one concept's children or parents
     * from the store at a time.
     */
    private static Set<Long> storeWalk(NavigationCalculator calculator, long start, boolean down) {
        Set<Long> found = new TreeSet<>();
        List<Long> waiting = new ArrayList<>();
        waiting.add(start);
        while (!waiting.isEmpty()) {
            long nid = waiting.removeLast();
            long[] next = (down ? calculator.unsortedChildrenOf(nid) : calculator.unsortedParentsOf(nid)).toArray();
            for (long reached : next) {
                if (found.add(reached)) {
                    waiting.add(reached);
                }
            }
        }
        return found;
    }

    private void compareEveryConcept(String name, NavigationCalculator calculator) {
        assertTrue(calculator.hierarchy().inMemory(), name + ": the answers compared come from memory");
        long links = 0;
        for (long nid : concepts) {
            Set<Long> below = storeWalk(calculator, nid, true);
            assertEquals(below, asSet(calculator.descendentsOf(nid)), name + ": descendants of " + nid);
            assertEquals(storeWalk(calculator, nid, false), asSet(calculator.ancestorsOf(nid)),
                    name + ": ancestors of " + nid);
            links += below.size();
        }
        assertTrue(links > concepts.length, name + ": the hierarchy compared is not an empty one: " + links);
    }

    /**
     * The tops and the bottoms of a set, against the store: a concept is a top when the walk up
     * from it meets no other concept of the set, and a bottom when the walk down meets none.
     */
    private static void compareTopsAndBottoms(String of, NavigationCalculator calculator, ConceptBitSet set) {
        Set<Long> tops = new TreeSet<>();
        Set<Long> bottoms = new TreeSet<>();
        set.forEach(nid -> {
            Set<Long> above = storeWalk(calculator, nid, false);
            above.remove(nid);
            if (above.stream().noneMatch(set::contains)) {
                tops.add(nid);
            }
            Set<Long> below = storeWalk(calculator, nid, true);
            below.remove(nid);
            if (below.stream().noneMatch(set::contains)) {
                bottoms.add(nid);
            }
        });
        NavigationHierarchy hierarchy = calculator.hierarchy();
        assertEquals(tops, asSet(hierarchy.withNoneAbove(set)), of + "members with no other member above");
        assertEquals(bottoms, asSet(hierarchy.withNoneBelow(set)), of + "members with no other member below");
    }

    /**
     * Asks which concepts of a set have a child, which reads the hierarchy into memory when it is not
     * there: unlike a walk, that question does not start in the store.
     */
    private static NavigationHierarchy inMemory(NavigationCalculator calculator) {
        NavigationHierarchy hierarchy = calculator.hierarchy();
        assertTrue(hierarchy.withChildren(ConceptBitSet.empty()).isEmpty(), "no concept of an empty set has a child");
        assertTrue(hierarchy.inMemory(), "the question read the hierarchy into memory");
        return hierarchy;
    }

    private List<ConceptBitSet> sampleSets(NavigationCalculator calculator) {
        List<ConceptBitSet> sets = new ArrayList<>();
        sets.add(ConceptBitSet.empty());
        sets.add(ConceptBitSet.of(PARENT.nid()));
        // a concept together with one below it
        sets.add(ConceptBitSet.of(PARENT.nid(), KernelConcept.CZECH_LANGUAGE.nid()));
        sets.add(ConceptBitSet.of(calculator.unsortedChildrenOf(KernelConcept.ROOT_VERTEX.nid()).toArray()));
        ConceptBitSet everySeventh = ConceptBitSet.empty();
        for (int i = 0; i < concepts.length; i += 7) {
            everySeventh.add(concepts[i]);
        }
        sets.add(everySeventh);
        sets.add(ConceptBitSet.of(concepts));
        return sets;
    }

    private static long[] everyConcept() {
        Set<Long> nids = ConcurrentHashMap.newKeySet();
        EntityService.get().forEachConceptEntity(concept -> nids.add(concept.nid()));
        long[] sorted = nids.stream().mapToLong(Long::longValue).toArray();
        Arrays.sort(sorted);
        return sorted;
    }

    private static Set<Long> asSet(LongIdCollection nids) {
        Set<Long> set = new TreeSet<>();
        for (long nid : nids.toArray()) {
            set.add(nid);
        }
        return set;
    }

    private static Set<Long> asSet(ConceptBitSet concepts) {
        Set<Long> set = new TreeSet<>();
        concepts.forEach(set::add);
        assertEquals(set.size(), concepts.size(), "a set's size is the number of its concepts");
        return set;
    }

    // ── Changes to the knowledge base ────────────────────────────────────────

    private static StampEntity<?> stamp(Transaction transaction, State state) {
        ViewCoordinateRecord coordinate = Calculators.View.Default().viewCoordinateRecord();
        return transaction.getStamp(state, coordinate.getAuthorNidForChanges(),
                coordinate.getDefaultModuleNid(), coordinate.getDefaultPathNid());
    }

    /** Writes a version of a concept's navigation semantic with one more concept in one of its fields. */
    private static void writeLink(Transaction transaction, StampEntity<?> stamp, NavigationCalculator calculator,
                                  long patternNid, long conceptNid, ConceptFacade fieldMeaning, long addedNid) {
        StampCalculator stamps = Calculators.Stamp.DevelopmentLatest();
        Latest<PatternEntityVersion> pattern = stamps.latest(patternNid);
        int field = pattern.get().indexForMeaning(fieldMeaning);
        SemanticEntity<?> semantic = EntityService.get().semanticsForComponentOfPattern(conceptNid, patternNid)
                .findFirst().orElseThrow();
        Latest<SemanticEntityVersion> latest = stamps.latest(semantic.nid());
        List<Object> fields = new ArrayList<>(latest.get().fieldValues().toList());
        long[] listed = ((LongIdCollection) fields.get(field)).toArray();
        long[] withAdded = Arrays.copyOf(listed, listed.length + 1);
        withAdded[listed.length] = addedNid;
        fields.set(field, LongIds.set.of(withAdded));
        SemanticRecord updated = stamps.updateFields(semantic.nid(), Lists.immutable.ofAll(fields), stamp.nid());
        transaction.addComponent(updated);
        EntityService.get().putEntity(updated);
    }

    private static DiTreeEntity parents(ConceptFacade... parents) {
        LogicalExpressionBuilder builder = new LogicalExpressionBuilder();
        builder.NecessarySet(builder.And(Arrays.stream(parents)
                .map(builder::ConceptAxiom).toArray(LogicalAxiom.Atom[]::new)));
        return (DiTreeEntity) builder.build().sourceGraph();
    }

    private static void stateDefinition(ViewCalculator view, ConceptFacade concept, DiTreeEntity definition) {
        long statedPattern = view.viewCoordinateRecord().logicCoordinate().statedAxiomsPatternNid();
        SemanticEntity<?> stated = EntityService.get().semanticsForComponentOfPattern(concept.nid(), statedPattern)
                .findFirst().orElseThrow();
        Transaction transaction = Transaction.make("Restate " + concept);
        StampEntity<?> stamp = stamp(transaction, State.ACTIVE);
        SemanticRecord updated = view.stampCalculator().updateFields(stated.nid(),
                Lists.immutable.of(definition), stamp.nid());
        transaction.addComponent(updated);
        EntityService.get().putEntity(updated);
        transaction.commit();
    }

    private static void classify() throws Exception {
        ReasonerService reasoner = PluggableService.load(ReasonerService.class).stream()
                .map(ServiceLoader.Provider::get).findFirst().orElseThrow();
        reasoner.init(Calculators.View.Default(), KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN,
                KernelPattern.EL_PLUS_PLUS_INFERRED_AXIOMS_PATTERN);
        reasoner.extractData(quiet());
        reasoner.loadData(quiet());
        reasoner.computeInferences();
        reasoner.buildNecessaryNormalForm();
        reasoner.writeInferredResults();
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
