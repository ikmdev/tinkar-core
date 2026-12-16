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
package dev.ikm.tinkar.coordinate.stamp.calculator;

import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import dev.ikm.tinkar.common.service.internal.EntityStore;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import dev.ikm.tinkar.common.id.LongIdSet;
import dev.ikm.tinkar.common.service.CachingService;
import dev.ikm.tinkar.common.service.DiagnosticText;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.util.functional.TriConsumer;
import dev.ikm.tinkar.coordinate.PathService;
import dev.ikm.tinkar.coordinate.stamp.StampBranchRecord;
import dev.ikm.tinkar.coordinate.stamp.StampCoordinate;
import dev.ikm.tinkar.coordinate.stamp.StampCoordinateRecord;
import dev.ikm.tinkar.coordinate.stamp.StampPath;
import dev.ikm.tinkar.coordinate.stamp.StampPathImmutable;
import dev.ikm.tinkar.coordinate.stamp.StampPosition;
import dev.ikm.tinkar.coordinate.stamp.StampPositionRecord;
import dev.ikm.tinkar.coordinate.stamp.StateSet;
import dev.ikm.tinkar.entity.*;
import dev.ikm.tinkar.entity.EntityText;
import dev.ikm.tinkar.entity.graph.DiTreeVersion;
import dev.ikm.tinkar.entity.graph.VersionVertex;
import dev.ikm.tinkar.terms.DefaultsTemplateTerm;
import dev.ikm.tinkar.terms.State;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.list.primitive.ImmutableLongList;
import org.eclipse.collections.api.set.ImmutableSet;
import org.eclipse.collections.api.set.primitive.ImmutableLongSet;
import org.eclipse.collections.api.set.primitive.MutableLongSet;
import org.eclipse.collections.impl.factory.primitive.LongLists;
import org.eclipse.collections.impl.factory.primitive.LongSets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

/**
 * The Class RelativePositionCalculator.
 *
 * 
 */
public class StampCalculatorWithCache implements StampCalculator {
    /**
     * The Constant LOG.
     */
    private static final Logger LOG = LoggerFactory.getLogger(StampCalculatorWithCache.class);

    private static final Cache<StampCoordinateRecord, StampCalculatorWithCache> SINGLETONS = Caffeine.newBuilder().weakValues().build();
    /**
     * The coordinate.
     */
    private final StampCoordinateRecord filter;
    private final StateSet allowedStates;
    private final ConcurrentHashMap<Long, ImmutableSet<StampBranchRecord>> branchMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Boolean> stampOnRoute = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Boolean> stampIsAllowedState = new ConcurrentHashMap<>();
    /**
     * Mapping from pathNid to each segment for that pathNid. There is one entry
     * for each path reachable antecedent to the destination position of the
     * computer.
     */
    private final ConcurrentHashMap<Long, Segment> pathNidSegmentMap = new ConcurrentHashMap<>();
    private final Cache<Long, Latest<PatternEntityVersion>> patternVersionCache = Caffeine.newBuilder().maximumSize(512).build();
    /**
     * The key of the pattern field index caches: a pattern and the meaning or purpose of one of its
     * fields. Two nids, which a {@code long} held when nids were {@code int}.
     */
    private record PatternFieldKey(long patternNid, long fieldNid) {
    }

    private final Cache<PatternFieldKey, OptionalInt> indexForMeaningCache = Caffeine.newBuilder().maximumSize(1024).build();
    private final Cache<PatternFieldKey, OptionalInt> indexForPurposeCache = Caffeine.newBuilder().maximumSize(1024).build();
    private final Cache<Long, Latest<EntityVersion>> latestCache = Caffeine.newBuilder().maximumSize(10_240).build();
    private final CacheInvalidationSubscriber cacheInvalidationSubscriber = new CacheInvalidationSubscriber();
    private final CacheInvalidationIfPatternSubscriber cacheInvalidationIfPatternSubscriber = new CacheInvalidationIfPatternSubscriber();
    /**
     * The error count.
     */
    private int errorCount = 0;

    /**
     * Instantiates a new relative position stampCoordinateRecord.
     *
     * @param filter the coordinate
     */
    private StampCalculatorWithCache(StampCoordinateRecord filter) {
        //For the internal callback to populate the cache
        this.filter = filter;
        setupPathNidSegmentMap(filter.stampPosition().toStampPositionImmutable());
        this.allowedStates = filter.allowedStates();
        this.cacheInvalidationSubscriber.addCaches(patternVersionCache, latestCache);
        Entity.provider().addSubscriberWithWeakReference(this.cacheInvalidationSubscriber);
        this.cacheInvalidationIfPatternSubscriber.addCaches(indexForMeaningCache, indexForPurposeCache);
        Entity.provider().addSubscriberWithWeakReference(this.cacheInvalidationIfPatternSubscriber);
    }

    /**
     * Instantiates a single-shot calculator for path-bootstrap resolution, bypassing
     * the recursive path-origin walk of the regular constructor. The segment map is
     * built directly from {@code orderedSegmentPathNids}: the first entry is the
     * destination path of the coordinate's position, and each later entry is
     * antecedent to every entry before it. All segments end at the coordinate's
     * position time.
     *
     * <p>{@link PathProvider} resolves multi-version path-origins semantics with these
     * instances. The regular constructor cannot serve there: it resolves path origins
     * through {@link dev.ikm.tinkar.coordinate.PathService} — the very computation in
     * flight when {@code PathProvider} needs a calculator — and re-entering
     * {@link #getCalculator(StampCoordinateRecord)} from that resolution can deadlock
     * the singleton cache on the coordinate under construction. No cache-invalidation
     * subscribers are registered because instances are used for a single resolution
     * and discarded.
     *
     * @param filter                 the stamp coordinate to evaluate against
     * @param orderedSegmentPathNids path nids forming the segment map: destination
     *                               first, progressively more antecedent; duplicate
     *                               entries are ignored
     */
    StampCalculatorWithCache(StampCoordinateRecord filter, long[] orderedSegmentPathNids) {
        this.filter = filter;
        this.allowedStates = filter.allowedStates();
        int segmentSequence = 0;
        final ConcurrentSkipListSet<Integer> precedingSegments = new ConcurrentSkipListSet<>();
        for (long pathNid : orderedSegmentPathNids) {
            if (pathNidSegmentMap.containsKey(pathNid)) {
                continue;
            }
            final Segment segment = new Segment(segmentSequence++, pathNid,
                    filter.stampPosition().time(), precedingSegments);
            pathNidSegmentMap.put(pathNid, segment);
            precedingSegments.add(segment.segmentSequence);
        }
    }

    /**
     * Gets the stampCoordinateRecord.
     *
     * @param filter the filter
     * @return the stampCoordinateRecord
     */
    public static StampCalculatorWithCache getCalculator(StampCoordinateRecord filter) {
        return SINGLETONS.get(filter,
                filterKey -> new StampCalculatorWithCache(filter));
    }

    /**
     * Orders two stamps by path, the path nearest the primordial path first, then by time, then by
     * stamp nid: a total order that depends on no coordinate, so every view orders a change
     * chronology alike, including versions on paths its own coordinate cannot see.
     *
     * @param stampNid1 the first stamp
     * @param stampNid2 the second stamp
     * @return negative, zero or positive as the first stamp comes before, is, or comes after the second
     */
    public static int comparePathThenTime(long stampNid1, long stampNid2) {
        StampEntity stamp1 = Entity.getStamp(stampNid1);
        StampEntity stamp2 = Entity.getStamp(stampNid2);
        int byDistance = getDistance(StampPositionRecord.make(stamp1.time(), stamp1.pathNid()))
                .compareTo(getDistance(StampPositionRecord.make(stamp2.time(), stamp2.pathNid())));
        if (byDistance != 0) {
            return byDistance;
        }
        return Long.compare(stampNid1, stampNid2);
    }

    private static BigInteger getDistance(StampPosition position) {
        int pathDistanceFromOrigin = pathDistanceFromOrigin(0, position.toStampPositionImmutable());
        return BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.valueOf(pathDistanceFromOrigin)).add(BigInteger.valueOf(position.time()));
    }

    private static int pathDistanceFromOrigin(int cumulativeDistance, StampPositionRecord positionImmutable) {
        if (positionImmutable.getPathForPositionNid() != KernelConcept.PRIMORDIAL_PATH.nid()) {
            int computedDistance = Integer.MAX_VALUE;
            for (StampPositionRecord origin : positionImmutable.getPathOrigins()) {
                computedDistance = Math.min(computedDistance, pathDistanceFromOrigin(cumulativeDistance + 1, origin));
            }
            return computedDistance;
        }
        return cumulativeDistance;
    }

    public static RelativePosition getRelativePosition(long stampNid1, long stampNid2) {
        if (stampNid1 == stampNid2) {
            return RelativePosition.EQUAL;
        }
        StampEntity stamp1 = Entity.getStamp(stampNid1);
        StampEntity stamp2 = Entity.getStamp(stampNid2);

        if (stamp1.pathNid() == stamp2.pathNid()) {
            if (stamp1.time() < stamp2.time()) {
                return RelativePosition.BEFORE;
            }

            if (stamp1.time() > stamp2.time()) {
                return RelativePosition.AFTER;
            }

            return RelativePosition.EQUAL;
        }

        if (traverseOrigins(stampNid1, getStampPath(stamp2.pathNid())) == RelativePosition.BEFORE) {
            return RelativePosition.BEFORE;
        }

        return traverseOrigins(stampNid2, getStampPath(stamp1.pathNid()));
    }

    private static RelativePosition traverseOrigins(long pathNid, StampPath stampPath) {
        // The stamp path object contains the origins...
        throw new UnsupportedOperationException();
    }

    public static StampPath getStampPath(long stampPathNid) {
        //        if (exists(stampPathNid)) {
//            return this.pathMap.get(stampPathNid);
//        }
//
        final Optional<StampPathImmutable> stampPath = constructFromSemantics(stampPathNid);

        if (stampPath.isPresent()) {
            return stampPath.get();
        }

        throw new IllegalStateException("No path for: " + DiagnosticText.component(stampPathNid));
    }

    private static Optional<StampPathImmutable> constructFromSemantics(long stampPathNid) {
        long[] nids = EntityStore.current().semanticNidsForComponentOfPattern(stampPathNid, KernelPattern.PATHS_PATTERN.nid());
        if (nids.length == 1) {
            long pathId = nids[0];
            assert pathId == stampPathNid :
                    "pathId: " + pathId + " stampPathSequence: " + stampPathNid;
            final StampPathImmutable stampPath = StampPathImmutable.make(stampPathNid);
            //this.pathMap.put(stampPathNid, stampPath);
            return Optional.of(stampPath);
        } else {
            throw new UnsupportedOperationException("Expected one path semantic for " + DiagnosticText.component(stampPathNid)
                    + ", found " + nids.length);
        }
    }

    public static boolean exists(int pathConceptId) {
        throw new UnsupportedOperationException();
//        if (this.pathMap.containsKey(pathConceptId)) {
//            return true;
//        }
//
//        final Optional<StampPathImmutable> stampPath = constructFromSemantics(pathConceptId);
//
//        return stampPath.isPresent();
    }

    public static long[] getModuleWithOrigins(StampPositionRecord stampPositionRecord, long moduleNid) {
        StampCoordinateRecord stampCoordinate = StampCoordinateRecord.make(StateSet.ACTIVE, stampPositionRecord);
        StampCalculator stampCalculator = stampCoordinate.stampCalculator();
        List<Long> modulesInPriorityOrder = new ArrayList<>();
        // Aggregate Origin/Extended Modules
        LinkedList<Long> stack = new LinkedList<>();
        stack.add(moduleNid);
        while (!stack.isEmpty()) {
            long currModuleNid = stack.pop();
            if (modulesInPriorityOrder.contains(currModuleNid)) {
                LOG.warn("Found Module_Origin cycle containing module: {}", EntityHandle.get(currModuleNid).expectEntity().entityToString());
                continue;
            }
            modulesInPriorityOrder.add(currModuleNid);
            EntityService.get().forEachSemanticForComponentOfPattern(currModuleNid,
                    KernelPattern.MODULE_ORIGINS_PATTERN.nid(), (moduleOriginSemantic) -> {
                        stampCalculator.latest(moduleOriginSemantic).ifPresent(latestModuleOriginSemanticVersion -> {
                            LongIdSet moduleOrigins = (LongIdSet) latestModuleOriginSemanticVersion.fieldValues().get(0);
                            stack.addAll(moduleOrigins.mapToList(i -> i).reversed());
                        });
                    });
        }
        return modulesInPriorityOrder.stream().mapToLong(i -> i).toArray();
    }

    @Override
    public Stream<Latest<SemanticEntityVersion>> streamLatestVersionForPattern(long patternNid) {
        long[] semanticNids = EntityStore.current().semanticNidsOfPattern(patternNid);
        ImmutableLongList nidsAsList = LongLists.immutable.of(semanticNids);
        return nidsAsList.primitiveStream().mapToObj(nid -> latestForVersionIteration(nid));
    }

    @Override
    public <V extends EntityVersion> Latest<V> latest(long nid) {
        EntityHandle entityHandle = EntityHandle.get(nid);
        if (entityHandle.isPresent()) {
            return (Latest<V>) latestCache.get(nid, latestNid ->
                     this.latest((Entity<EntityVersion>) entityHandle.expectEntity()));
        }
        return Latest.empty();
    }

    @Override
    public <V extends EntityVersion> Latest<V> latestNoCache(long nid) {
        EntityHandle entityHandle = EntityHandle.get(nid);
        if (entityHandle.isPresent()) {
            return (Latest<V>) this.latest(entityHandle.expectEntity());
        }
        return Latest.empty();
    }

    /**
     * Computes the latest version of a component for a version-iteration operation:
     * versions stamped in {@link DefaultsTemplateTerm#DEFAULTS_AND_TEMPLATES_MODULE}
     * are excluded (IKE-Network/ike-issues#886), so defaults/template chronologies
     * yield an empty {@link Latest}. Uncached — the shared latest cache holds the
     * inclusive results the single-component surfaces return, and iteration workloads
     * would thrash it anyway (see {@link #latestNoCache(long)}).
     *
     * @param nid the nid of the component to calculate the latest version for
     * @param <V> the type of EntityVersion
     * @return the latest non-defaults version at this calculator's position
     */
    private <V extends EntityVersion> Latest<V> latestForVersionIteration(long nid) {
        EntityHandle entityHandle = EntityHandle.get(nid);
        if (entityHandle.isPresent()) {
            return (Latest<V>) this.latest((Entity<EntityVersion>) entityHandle.expectEntity(), true);
        }
        return Latest.empty();
    }

    public <V extends EntityVersion> List<DiTreeVersion<V>> getVersionGraphList(Entity<V> chronicle) {
        return getVersionGraphList(chronicle.versions());
    }

    /**
     * Gets the latest EntityVersion.
     *
     * @param chronicle the chronicle
     * @return the latest version; none when no version is on this calculator's route in an allowed
     *         state, as for a chronicle that reads with no versions because every one of them was
     *         canceled
     */
    public <V extends EntityVersion> Latest<V> latest(Entity<V> chronicle) {
        return latest(chronicle, false);
    }

    /**
     * Computes the latest version of a chronicle, optionally excluding
     * defaults/template content. The exclusion is a module check during the stamp
     * evaluation this calculator already performs — a version stamped in
     * {@link DefaultsTemplateTerm#DEFAULTS_AND_TEMPLATES_MODULE} is treated as not on
     * route — and is requested only by the version-iteration operations
     * (IKE-Network/ike-issues#886). Because every version of a defaults/template
     * chronology is in that module (the category's live-and-die invariant), exclusion
     * makes such a chronology yield an empty {@link Latest} under iteration, while
     * single-component surfaces ({@link #latest(long)}, {@link #latest(Entity)}) still
     * resolve it — which is what the {@code getDefault}/{@code getTemplate} accessors
     * rely on.
     *
     * @param chronicle                   the chronicle
     * @param excludeDefaultsAndTemplates whether versions stamped in the
     *                                    defaults/templates module are excluded
     * @param <V>                         the type of EntityVersion
     * @return the latest version at this calculator's position; none for a chronicle with no
     *         versions
     */
    private <V extends EntityVersion> Latest<V> latest(Entity<V> chronicle, boolean excludeDefaultsAndTemplates) {
        if (chronicle == null) {
            return Latest.empty();
        }
        if (chronicle instanceof StampEntity<?> stamp) {
            return (Latest<V>) (Latest<?>) latestOfStamp(stamp, excludeDefaultsAndTemplates);
        }

        final ImmutableList<V> versions = chronicle.versions();

        if (versions.isEmpty()) {
            // A store reads a record without its canceled versions, so a component whose every
            // version was canceled (a new one that was written and then discarded) keeps its
            // record and reads with none. Nothing of it is on a route, which is also the answer
            // for a record read before the cancel, whose canceled versions the loop below passes
            // over (IKE-Network/ike-issues#1444).
            return Latest.empty();
        }

        final MutableList<EntityVersion> latestVersionList = Lists.mutable.ofInitialCapacity(Math.min(versions.size(), 4));

        for (V newVersionToTest : versions) {
            StampEntity stamp = newVersionToTest.stamp();
            // A canceled stamp has the time Long.MIN_VALUE and is on no route.
            if (stamp != null && stamp.time() > Long.MIN_VALUE
                    && !(excludeDefaultsAndTemplates
                            && stamp.moduleNid() == DefaultsTemplateTerm.DEFAULTS_AND_TEMPLATES_MODULE.nid())
                    && onRoute(stamp)) {
                if (latestVersionList.isEmpty()) {
                    latestVersionList.add(newVersionToTest);
                } else {
                    handlePart(latestVersionList, newVersionToTest);
                }
            }
        }

        latestVersionList.removeIf(version -> !allowedStates.contains(version.state()));

        if (latestVersionList.isEmpty()) {
            return new Latest<>();
        }

        if (latestVersionList.size() == 1) {
            return (Latest<V>) new Latest<>(latestVersionList.get(0));
        }

        return (Latest<V>) new Latest<>(latestVersionList.get(0), latestVersionList.subList(1, latestVersionList.size()));
    }

    /**
     * The latest version of a STAMP. A STAMP's versions are not changes made under other STAMPs
     * but its own lifecycle: minted uncommitted, then committed or canceled, and each version names
     * the STAMP itself as its stamp. Ordered by stamp, as the versions of other chronologies are,
     * every pair sits at one position ({@link RelativePosition#EQUAL}), which for any other
     * chronology means two versions at one time on one path, malformed data. Its latest version is
     * the one {@link StampEntity#lastVersion()} makes effective, committed over uncommitted, when
     * the view sees it: on the route, in an allowed state, and outside the defaults/templates module
     * when that module is excluded. Komet reads a STAMP this way while a comment on it is pending,
     * as the commit narrator's comment is before it commits.
     *
     * @param stamp                       the STAMP
     * @param excludeDefaultsAndTemplates whether a STAMP in the defaults/templates module is excluded
     * @return the STAMP's effective version, or none when the view does not see it
     */
    private Latest<StampEntityVersion> latestOfStamp(StampEntity<?> stamp, boolean excludeDefaultsAndTemplates) {
        if (stamp.versions().isEmpty()) {
            throw new IllegalStateException("No versions for: " + EntityText.diagnostic(stamp));
        }
        StampEntityVersion effective = stamp.lastVersion();
        // A canceled stamp has the time Long.MIN_VALUE and is on no route.
        if (effective.time() == Long.MIN_VALUE
                || (excludeDefaultsAndTemplates
                        && effective.moduleNid() == DefaultsTemplateTerm.DEFAULTS_AND_TEMPLATES_MODULE.nid())
                || !onRoute(stamp)
                || !allowedStates.contains(effective.state())) {
            return new Latest<>();
        }
        return new Latest<>(effective);
    }

    @Override
    public StateSet allowedStates() {
        return allowedStates;
    }

    /**
     * Relative position.
     *
     * @param stampNid the stamp sequence 1
     * @param stampNid2 the stamp sequence 2
     * @return the relative position
     */
    public RelativePosition relativePosition(long stampNid, long stampNid2) {
        if (!(onRoute(stampNid) && onRoute(stampNid2))) {
            return RelativePosition.UNREACHABLE;
        }

        return fastRelativePosition(stampNid, stampNid2);
    }

    @Override
    public void forEachSemanticVersionOfPattern(long patternNid, BiConsumer<SemanticEntityVersion, PatternEntityVersion> procedure) {
        Latest<PatternEntityVersion> latestPatternVersion = this.latest(patternNid);
        latestPatternVersion.ifPresent(patternEntityVersion -> EntityStore.current().forEachSemanticNidOfPattern(patternNid, semanticNid -> {
            Latest<SemanticEntityVersion> latestSemanticVersion = this.latestIfSemanticOfPattern(semanticNid, patternNid);
            latestSemanticVersion.ifPresent(semanticEntityVersion -> procedure.accept(semanticEntityVersion, patternEntityVersion));
        }));
    }

    @Override
    public void forEachSemanticVersionOfPattern(long patternNid, long[] semanticNids, int from, int to,
                                                BiConsumer<SemanticEntityVersion, PatternEntityVersion> procedure) {
        java.util.Objects.checkFromToIndex(from, to, semanticNids.length);
        Latest<PatternEntityVersion> latestPatternVersion = this.latest(patternNid);
        latestPatternVersion.ifPresent(patternEntityVersion -> {
            for (int index = from; index < to; index++) {
                Latest<SemanticEntityVersion> latestSemanticVersion =
                        this.latestIfSemanticOfPattern(semanticNids[index], patternNid);
                latestSemanticVersion.ifPresent(semanticEntityVersion ->
                        procedure.accept(semanticEntityVersion, patternEntityVersion));
            }
        });
    }

    @Override
    public void forEachSemanticVersionOfPatternParallel(long patternNid, BiConsumer<SemanticEntityVersion, PatternEntityVersion> procedure) {
        // latest() when providing a nid does use the cache. It's ok to get the pattern from the cache, not the individual entities
        Latest<PatternEntityVersion> latestPatternVersion = this.latest(patternNid);
        latestPatternVersion.ifPresent(patternEntityVersion -> {
            long[] semanticNidsOfPattern = EntityStore.current().semanticNidsOfPattern(patternNid);
            EntityStore.current().forEachParallel(LongLists.immutable.of(semanticNidsOfPattern), (byte[] bytes, long nid) -> {
                if (bytes != null) {
                    Entity<EntityVersion> semanticRecord = EntityFactory.make(bytes);
                    // latest() when providing an entity does not use the cache.
                    Latest<EntityVersion> latestSemanticVersion = latest(semanticRecord, true);
                    latestSemanticVersion.ifPresent(semanticVersion -> procedure.accept((SemanticEntityVersion) semanticVersion, patternEntityVersion));
                }
            });
        });
    }

    @Override
    public void forEachSemanticVersionInSetOfPatternParallel(ImmutableLongSet semanticNidSet, long patternNid,
                                                             BiConsumer<SemanticEntityVersion, PatternEntityVersion> procedure) {
        // latest() when providing a nid does use the cache. It's ok to get the pattern from the cache, not the individual entities
        Latest<PatternEntityVersion> latestPatternVersion = this.latest(patternNid);
        latestPatternVersion.ifPresent(patternEntityVersion -> {
            EntityStore.current().forEachParallel(semanticNidSet.toSortedList().toImmutable(), (byte[] bytes, long nid) -> {
                if (bytes != null) {
                    Entity<EntityVersion> semanticRecord = EntityFactory.make(bytes);
                    // latest() when providing an entity does not use the cache.
                    Latest<EntityVersion> latestSemanticVersion = latest(semanticRecord, true);
                    latestSemanticVersion.ifPresent(semanticVersion -> procedure.accept((SemanticEntityVersion) semanticVersion, patternEntityVersion));
                }
            });
        });
    }


    @Override
    public void forEachSemanticVersionForComponent(long componentNid,
                                                   BiConsumer<SemanticEntityVersion, EntityVersion> procedure) {
        Latest<EntityVersion> latestEntityVersion = this.latest(componentNid);
        latestEntityVersion.ifPresent(entityVersion -> EntityStore.current().forEachSemanticNidForComponent(componentNid, semanticNid -> {
            Latest<SemanticEntityVersion> latestSemanticVersion = this.latestForVersionIteration(semanticNid);
            latestSemanticVersion.ifPresent(semanticEntityVersion -> procedure.accept(semanticEntityVersion, entityVersion));
        }));
    }

    @Override
    public void forEachSemanticVersionForComponentOfPattern(long componentNid, long patternNid,
                                                            TriConsumer<SemanticEntityVersion, EntityVersion, PatternEntityVersion> procedure) {
        Latest<EntityVersion> latestComponentVersion = this.latest(componentNid);
        latestComponentVersion.ifPresent(entityVersion -> {
            Latest<PatternEntityVersion> latestPatternVersion = this.latest(patternNid);
            latestPatternVersion.ifPresent(patternEntityVersion ->
                    EntityStore.current().forEachSemanticNidForComponentOfPattern(componentNid, patternNid, semanticNid -> {
                        Latest<SemanticEntityVersion> latestSemanticVersion = this.latestForVersionIteration(semanticNid);
                        latestSemanticVersion.ifPresent(semanticEntityVersion -> procedure.accept(semanticEntityVersion, entityVersion, patternEntityVersion));
                    }));
        });
    }

    @Override
    public void forEachSemanticVersionWithFieldsForComponent(long componentNid,
                                                             TriConsumer<SemanticEntityVersion, ImmutableList<? extends Field>, EntityVersion> procedure) {
        forEachSemanticVersionForComponent(componentNid,
                (semanticEntityVersion, entityVersion) -> {
                    Latest<PatternEntityVersion> latestPatternEntityVersion = latestPatternEntityVersion(semanticEntityVersion.patternNid());
                    latestPatternEntityVersion.ifPresent(patternEntityVersion -> {
                        procedure.accept(semanticEntityVersion, semanticEntityVersion.fields(), entityVersion);
                    });
                });
    }

    @Override
    public Latest<PatternEntityVersion> latestPatternEntityVersion(long patternNid) {
        return patternVersionCache.get(patternNid, nid -> latest(patternNid));
    }

    @Override
    public OptionalInt getIndexForMeaning(long patternNid, long meaningNid) {
        PatternFieldKey patternMeaningKey = new PatternFieldKey(patternNid, meaningNid);
        indexForMeaningCache.invalidateAll();
        return indexForMeaningCache.get(patternMeaningKey, key -> {
            Latest<PatternEntityVersion> latestPatternVersion = latestPatternEntityVersion(patternNid);
            if (latestPatternVersion.isPresent()) {
                OptionalInt optionalIndexForMeaning;
                int indexForMeaning = latestPatternVersion.get().indexForMeaning(meaningNid);
                if (indexForMeaning < 0) {
                    optionalIndexForMeaning = OptionalInt.empty();
                } else {
                    optionalIndexForMeaning = OptionalInt.of(indexForMeaning);
                }
                return optionalIndexForMeaning;
            }
            return OptionalInt.empty();
        });
    }

    @Override
    public OptionalInt getIndexForPurpose(long patternNid, long purposeNid) {
        PatternFieldKey patternMeaningKey = new PatternFieldKey(patternNid, purposeNid);
        return indexForPurposeCache.get(patternMeaningKey, key -> {
            Latest<PatternEntityVersion> latestPatternVersion = latestPatternEntityVersion(patternNid);
            if (latestPatternVersion.isPresent()) {
                OptionalInt optionalIndexForMeaning;
                int indexForPurpose = latestPatternVersion.get().indexForPurpose(purposeNid);
                if (indexForPurpose < 0) {
                    optionalIndexForMeaning = OptionalInt.empty();
                } else {
                    optionalIndexForMeaning = OptionalInt.of(indexForPurpose);
                }
                return optionalIndexForMeaning;
            }
            return OptionalInt.empty();
        });
    }

    @Override
    public <T> Latest<Field<T>> getFieldForSemantic(Latest<SemanticEntityVersion> latestSemanticVersion,
                                                    long criterionNid, FieldCriterion fieldCriterion) {
        if (latestSemanticVersion.isPresent()) {
            SemanticEntityVersion semanticVersion = latestSemanticVersion.get();
            Latest<PatternEntityVersion> latestPattern = latest(semanticVersion.patternNid());
            PatternEntityVersion patternVersion = latestPattern.get();
            OptionalInt optionalIndex = switch (fieldCriterion) {
                case MEANING -> getIndexForMeaning(semanticVersion.patternNid(), criterionNid);
                case PURPOSE -> getIndexForPurpose(semanticVersion.patternNid(), criterionNid);
            };
            if (optionalIndex.isPresent()) {
                int indexForCriterion = optionalIndex.getAsInt();
                FieldDefinitionRecord fieldDef = (FieldDefinitionRecord) patternVersion.fieldDefinitions().get(indexForCriterion);
                FieldRecord fieldRecord = new FieldRecord(semanticVersion.fieldValues().get(indexForCriterion),
                        semanticVersion.nid(), semanticVersion.stampNid(), fieldDef.patternNid(), fieldDef.indexInPattern());
                Latest<Field<T>> latestField = new Latest<>(fieldRecord);
                for (SemanticEntityVersion semanticVersionContradiction : latestSemanticVersion.contradictions()) {
                    latestField.addLatest(
                            new FieldRecord(semanticVersionContradiction.fieldValues().get(indexForCriterion),
                                    semanticVersionContradiction.nid(), semanticVersionContradiction.stampNid(), fieldDef.patternNid(), fieldDef.indexInPattern()));
                }
                return latestField;
            } else {
                return Latest.empty();
            }
        }
        return Latest.empty();
    }

    @Override
    public <T> Latest<Field<T>> getFieldForSemantic(long componentNid, long criterionNid, FieldCriterion
            fieldCriterion) {

        Latest<? extends EntityVersion> latestVersion = latest(componentNid);
        if (latestVersion.isPresent() && latestVersion.get() instanceof SemanticEntityVersion) {
            return getFieldForSemantic((Latest<SemanticEntityVersion>) latestVersion, criterionNid, fieldCriterion);
        }
        return Latest.empty();
    }

    /**
     * On route.
     *
     * @param stampNid the stamp sequence
     * @return true, if successful
     */
    public boolean onRoute(long stampNid) {
        if (stampOnRoute.containsKey(stampNid)) {
            return stampOnRoute.get(stampNid);
        }
        StampEntity stamp = Entity.getStamp(stampNid);
        return onRoute(stamp);
    }

    /**
     * Fast relative position.
     *
     * @param stampNid1 a stamp nid
     * @param stampNid2 a stamp nid
     * @return the relative position
     */
    public RelativePosition fastRelativePosition(long stampNid1,
                                                 long stampNid2) {
        StampEntity stamp1 = Entity.getStamp(stampNid1);
        StampEntity stamp2 = Entity.getStamp(stampNid2);

        return getRelativePosition(stamp1, stamp2);
    }

    public boolean onRoute(StampEntity stamp) {
        if (stampOnRoute.containsKey(stamp.nid())) {
            return stampOnRoute.get(stamp.nid());
        }
        final Segment seg = this.pathNidSegmentMap.get(stamp.pathNid());
        boolean returnValue = false;
        if (seg != null) {
            returnValue = seg.containsPosition(
                    stamp.pathNid(),
                    stamp.moduleNid(),
                    stamp.time());
        }
        // Held under the stamp's nid: the answer depends on its path, module and time together.
        // An uncommitted stamp's time is replaced at commit, so its answer is not held.
        if (stamp.time() != Long.MAX_VALUE) {
            stampOnRoute.put(stamp.nid(), returnValue);
        }
        return returnValue;
    }

    /**
     * Handle part.
     *
     * @param partsForPosition the parts for position
     * @param part             the part
     */
    private void handlePart(List<EntityVersion> partsForPosition, EntityVersion part) {
        // iterate backwards so we can remove items as we go.
        for (int i = partsForPosition.size() - 1; i >= 0; i--) {
            EntityVersion prevPartToTest = partsForPosition.get(i);
            switch (fastRelativePosition(part, prevPartToTest)) {
                case AFTER:
                    partsForPosition.remove(i);
                    break;

                case BEFORE:
                    return;

                case CONTRADICTION:
                    break;

                case EQUAL:
                    if (prevPartToTest.equals(part)) {
                        // part already added from another position.
                        // No need to add again.
                        return;
                    }

                    if (prevPartToTest.uncommitted() && part.uncommitted()) {
                        // Uncommitted parts should be treated as CONTRADICTION.
                        break;
                    }
                    // Can only have one part per time/path
                    // combination.

                    // Duplicate values encountered.
                    this.errorCount++;

                    if (this.errorCount < 5) {
                        LOG.warn("EQUAL indicates that data is malformed. Stamp: " + part.stamp() +
                                " Part:\n" + part + " \n  Part to test: \n" + prevPartToTest + "\n");
                    }
                    return;

                case UNREACHABLE:
                    // Should have failed mapper.onRoute(part)
                    // above.
                    throw new RuntimeException(RelativePosition.UNREACHABLE + " should never happen.");
            }
        }
        partsForPosition.add(part);
    }

    /**
     * Fast relative position.
     *
     * @param v1 the v 1
     * @param v2 the v 2
     * @return the relative position
     */
    public RelativePosition fastRelativePosition(EntityVersion v1,
                                                 EntityVersion v2) {
        StampEntity v1Stamp = v1.stamp();
        StampEntity v2Stamp = v2.stamp();
        return getRelativePosition(v1Stamp, v2Stamp);
    }

    public RelativePosition getRelativePosition(StampEntity stamp1, StampEntity stamp2) {
        final long ss1Time = stamp1.time();
        final long ss1ModuleNid = stamp1.moduleNid();
        final long ss1PathNid = stamp1.pathNid();
        final long ss2Time = stamp2.time();
        final long ss2ModuleNid = stamp2.moduleNid();
        final long ss2PathNid = stamp2.pathNid();

        if (ss1PathNid == ss2PathNid) {
            final Segment seg = this.pathNidSegmentMap.get(ss1PathNid);

            if (seg == null) {
                throw new IllegalStateException("Segment cannot be null.");
            }

            if (seg.containsPosition(ss1PathNid, ss1ModuleNid, ss1Time) &&
                    seg.containsPosition(ss2PathNid, ss2ModuleNid, ss2Time)) {
                if (ss1Time < ss2Time) {
                    return RelativePosition.BEFORE;
                }

                if (ss1Time > ss2Time) {
                    return RelativePosition.AFTER;
                }

                if (ss1Time == ss2Time) {
                    return RelativePosition.EQUAL;
                }
            }

            return RelativePosition.UNREACHABLE;
        }

        final Segment seg1 = this.pathNidSegmentMap.get(ss1PathNid);
        final Segment seg2 = this.pathNidSegmentMap.get(ss2PathNid);

        if ((seg1 == null) || (seg2 == null)) {
            return RelativePosition.UNREACHABLE;
        }

        if (!(seg1.containsPosition(ss1PathNid, ss1ModuleNid, ss1Time) &&
                seg2.containsPosition(ss2PathNid, ss2ModuleNid, ss2Time))) {
            return RelativePosition.UNREACHABLE;
        }

        if (seg1.precedingSegments.contains(seg2.segmentSequence)) {
            return RelativePosition.BEFORE;
        }

        if (seg2.precedingSegments.contains(seg1.segmentSequence)) {
            return RelativePosition.AFTER;
        }

        return RelativePosition.CONTRADICTION;
    }

    public <V extends
            EntityVersion> List<DiTreeVersion<V>> getVersionGraphList(ImmutableList<V> versionList) {
        SortedSet<VersionWithDistance<V>> versionWithDistances = new TreeSet<>();
        // A canceled version is on no route, as for latest: its time, Long.MIN_VALUE, would
        // otherwise make it the root its path's first real version is compared with.
        versionList.forEach(v -> {
            if (!v.canceled()) {
                versionWithDistances.add(new VersionWithDistance<>(v));
            }
        });

        final List<DiTreeVersion<V>> results = new ArrayList<>();

        int loopCheck = 0;
        while (!versionWithDistances.isEmpty()) {
            loopCheck++;
            if (loopCheck > 100) {
                throw new IllegalStateException("loopCheck = " + loopCheck);
            }
            DiTreeVersion.Builder treeBuilder = DiTreeVersion.builder();

            Set<VersionVertex<V>> leafNodes = new HashSet<>();
            SortedSet<VersionWithDistance<V>> nodesInTree = new TreeSet<>();
            for (VersionWithDistance versionWithDistance : versionWithDistances) {
                if (treeBuilder.getRoot() == null) {
                    VersionVertex root = VersionVertex.make(versionWithDistance.version);
                    treeBuilder.setRoot(root);
                    leafNodes.add(root);
                    nodesInTree.add(versionWithDistance);
                } else {
                    List<VersionVertex> leafList = new ArrayList<>(leafNodes);
                    boolean branched = false;
                    for (VersionVertex leafNode : leafList) {
                        if (branched) {
                            break;
                        }
                        switch (getRelativePosition(versionWithDistance.version, leafNode.version())) {
                            case AFTER:
                                VersionVertex newLeaf = VersionVertex.make(versionWithDistance.version);
                                treeBuilder.addEdge(newLeaf, leafNode);
                                nodesInTree.add(versionWithDistance);
                                leafNodes.remove(leafNode);
                                leafNodes.add(newLeaf);
                                break;
                            case EQUAL:
                                if (versionWithDistance.version.uncommitted() && leafNode.version().uncommitted()) {
                                    // Two uncommitted versions on one path do not supersede each other, as
                                    // latest treats them: each follows the other's predecessor, on a branch
                                    // of its own. Without a predecessor, the version is left for a graph of its own.
                                    Optional<VersionVertex> predecessor = treeBuilder.predecessor(leafNode);
                                    if (predecessor.isPresent()) {
                                        VersionVertex branch = VersionVertex.make(versionWithDistance.version);
                                        treeBuilder.addEdge(branch, predecessor.get());
                                        nodesInTree.add(versionWithDistance);
                                        leafNodes.add(branch);
                                    }
                                    branched = true;
                                    break;
                                }
                                // TODO handle different modules... ?
                                throw new IllegalStateException("Version can only be in one module at a time. \n"
                                        + EntityText.diagnostic(leafNode.version()) + "\n" + EntityText.diagnostic(versionWithDistance.version));
                            case BEFORE:
                                throw new IllegalStateException("Sort order error. \n"
                                        + EntityText.diagnostic(leafNode.version()) + "\n" + EntityText.diagnostic(versionWithDistance.version));
                            case UNREACHABLE:
                                // if not after by any leaf (unreachable from any leaf), then node will be left in set, and possibly added to next graph.
                                break;
                            default:
                                throw new IllegalStateException("Sort order error. Unhandled relative position:\n"
                                        + EntityText.diagnostic(leafNode.version()) + "\n" + EntityText.diagnostic(versionWithDistance.version) + "\n" +
                                        getRelativePosition(leafNode.version(), versionWithDistance.version));
                        }
                    }
                }
            }
            results.add(treeBuilder.build());
            versionWithDistances.removeAll(nodesInTree);
        }
        return results;
    }

    public RelativePosition getRelativePosition(EntityVersion v1, EntityVersion v2) {
        if (v1.stamp().pathNid() == v2.stamp().pathNid()) {
            if (v1.stamp().time() < v2.stamp().time()) {
                return RelativePosition.BEFORE;
            }

            if (v1.stamp().time() > v2.stamp().time()) {
                return RelativePosition.AFTER;
            }

            return RelativePosition.EQUAL;
        }
        return getRelativePosition(v1.stamp().nid(),
                StampPositionRecord.make(v2.stamp().time(), v2.stamp().pathNid()));
    }

    public RelativePosition getRelativePosition(long stampNid, StampPosition position) {
        StampEntity stampEntity = Entity.getStamp(stampNid);
        if (stampEntity.pathNid() == position.getPathForPositionNid()) {
            if (stampEntity.time() < position.time()) {
                return RelativePosition.BEFORE;
            }

            if (stampEntity.time() > position.time()) {
                return RelativePosition.AFTER;
            }

            return RelativePosition.EQUAL;
        }
        // need to see if after on branched path.

        switch (traverseForks(stampNid, position)) {
            case AFTER:
                return RelativePosition.AFTER;
        }

        // before or unreachable.
        return traverseOrigins(stampNid, getStampPath(position.getPathForPositionNid()));
    }

    private RelativePosition traverseForks(long stampNid, StampPosition position) {
        StampEntity stampEntity = Entity.getStamp(stampNid);
        long stampPathNid = stampEntity.pathNid();
        if (stampPathNid == position.getPathForPositionNid()) {
            throw new IllegalStateException("You must check for relative position on the same path before calling traverseForks: " +
                    //Get.stampService().describeStampSequence(stamp) +
                    " compared to a position on path: " + DiagnosticText.component(position.getPathForPositionNid()));
        }

        for (StampBranchRecord branch : getBranches(position.getPathForPositionNid())) {
            switch (traverseForks(stampPathNid, branch)) {
                case AFTER:
                    return RelativePosition.AFTER;
            }
        }
        return RelativePosition.UNREACHABLE;
    }

    private RelativePosition traverseForks(long stampPathNid, StampBranchRecord stampBranchRecord) {
        long pathOfBranchNid = stampBranchRecord.getPathOfBranchNid();
        if (pathOfBranchNid == stampPathNid) {
            return RelativePosition.AFTER;
        }
        for (StampBranchRecord branch : getBranches(stampBranchRecord.getPathOfBranchNid())) {
            switch (traverseForks(stampPathNid, branch)) {
                case AFTER:
                    return RelativePosition.AFTER;
            }
        }
        return RelativePosition.UNREACHABLE;
    }

    public ImmutableSet<StampBranchRecord> getBranches(long pathConceptNid) {
        return branchMap.computeIfAbsent(pathConceptNid, (pathNid) -> PathService.get().getPathBranches(pathConceptNid));
    }

    public StampCoordinateRecord filter() {
        return this.filter;
    }

    @Override
    public StampCoordinate stampCoordinate() {
        return this.filter;
    }

    /**
     * On route.
     *
     * @param version the version
     * @return true, if successful
     */
    public boolean onRoute(EntityVersion version) {
        return onRoute(version.stamp());
    }

    /**
     * To string.
     *
     * @return the string
     */
    @Override
    public String toString() {
        return "RelativePositionCalculator{" + this.filter + '}';
    }

    /**
     * Adds the origins to path nid segment map.
     *
     * @param destination       the destination
     * @param segmentSequence   the segment sequence
     * @param precedingSegments the preceding segments
     */

    // recursively called method
    private void addOriginsToPathNidSegmentMap(StampPositionRecord destination,
                                               AtomicInteger segmentSequence,
                                               ConcurrentSkipListSet<Integer> precedingSegments) {
        final Segment segment = new Segment(
                segmentSequence.getAndIncrement(),
                destination.getPathForPositionNid(),
                destination.time(),
                precedingSegments);

        // precedingSegments is cumulative, each recursive call adds another
        precedingSegments.add(segment.segmentSequence);
        Segment old = pathNidSegmentMap.put(destination.getPathForPositionNid(), segment);
        if (old != null) {
            LOG.error("Overwrite segment " + old +
                    " with " + segment + " for path " + destination.getPathForPositionConcept());
        }
        destination.getPathOrigins()
                .stream()
                .forEach((StampPositionRecord origin) ->
                        // Recursive call
                        addOriginsToPathNidSegmentMap(
                                origin,
                                segmentSequence,
                                precedingSegments)
                );
    }

    /**
     * Setup path nid segment map.
     *
     * @param destination the destination
     * @return the open int object hash map
     */
    private void setupPathNidSegmentMap(StampPositionRecord destination) {
        final AtomicInteger segmentSequence = new AtomicInteger(0);

        // the sequence of the preceding segments is set in the recursive
        // call.
        final ConcurrentSkipListSet<Integer> precedingSegments = new ConcurrentSkipListSet<>();

        // call to recursive method...
        addOriginsToPathNidSegmentMap(destination,
                segmentSequence,
                precedingSegments);
    }

    /**
     * Checks if latest active.
     *
     * @param stampNids A stream of stampNids from which the latest is
     *                  found, and then tested to determine if the latest is active.
     * @return true if any of the latest stampNids (may be multiple in the
     * case of a contradiction) are active.
     */
    public boolean isLatestActive(long[] stampNids) {
        for (long stampNid : getLatestStampNidsAsSet(stampNids)) {
            StampEntity stamp = Entity.getStamp(stampNid);
            if (State.fromConceptNid(stamp.stateNid()) == State.ACTIVE) {
                return true;
            }
        }
        return false;
    }

    /**
     * Gets the latest stamp sequences as an array, allowing uncommitted stamps.
     * The latest stamp sequences independent of allowed states of the stamp coordinate are identified.
     * Then, if those latest stamp's status values are included in the allowed states, then the stamps are included in the result.
     * If none of the latest stamps are of an allowed state, then an empty set is returned.
     *
     * @param stampNids the input stamp sequences
     * @return the latest stamp sequences as an array. Empty array if none of the
     * latest stamps match the allowed states of the stamp coordinate.
     */
    public long[] getLatestStampNidsAsSet(long[] stampNids) {

        MutableLongSet stampsForPosition = LongSets.mutable.empty();
        for (long stampToCompare : stampNids) {
            handleStamp(stampsForPosition, stampToCompare, true);
        }

        return getResults(stampsForPosition);
    }

    /**
     * Handle stamp.
     *
     * @param stampsForPosition the stamps for position
     * @param stampNid          the stamp sequence
     */
    private void handleStamp(MutableLongSet stampsForPosition, long stampNid, boolean allowUncommitted) {

        if (!allowUncommitted) {
            throw new UnsupportedOperationException();

//            if (getStampService()
//                    .isUncommitted(stampNid)) {
//                return;
//            }
        }

        if (!onRoute(stampNid)) {
            return;
        }

        if (stampsForPosition.isEmpty()) {
            stampsForPosition.add(stampNid);
            return;
        }

        // create a list of values so we don't have any
        // concurrent modification issues with removing/adding
        // items to the stampsForPosition.
        final ImmutableLongSet stampsToCompare = LongSets.immutable.ofAll(stampsForPosition);

        stampsToCompare.forEach(prevStamp -> {
            switch (fastRelativePosition(stampNid, prevStamp)) {
                case AFTER:
                    stampsForPosition.remove(prevStamp);
                    stampsForPosition.add(stampNid);
                    break;

                case BEFORE:
                    break;

                case CONTRADICTION:
                    stampsForPosition.add(stampNid);
                    break;

                case EQUAL:

                    // Can only have one stampNid per time/path
                    // combination.
                    if (prevStamp == stampNid) {
                        // stampNid already added from another position.
                        // No need to add again.
                        break;
                    }

                    // Duplicate values encountered.  Likely two stamps at the same time on different modules.
                    //TODO this should be using the module preference order to determine which one to put at the top...
                    stampsForPosition.add(stampNid);
                    break;

                case UNREACHABLE:

                    // nothing to do...
                    break;

                default:
                    throw new UnsupportedOperationException(
                            "n Can't handle: " + fastRelativePosition(
                                    stampNid,
                                    prevStamp));
            }
        });

    }

    private long[] getResults(MutableLongSet stampsForPosition) {
        MutableLongSet resultList = LongSets.mutable.of();

        stampsForPosition.forEach(stampNid -> {
            if (isAllowedState(stampNid)) {
                resultList.add(stampNid);
            }
        });
        return resultList.toArray();
    }

    private boolean isAllowedState(long stampNid) {
        if (stampIsAllowedState.containsKey(stampNid)) {
            return stampIsAllowedState.get(stampNid);
        }
        StampEntity stamp = Entity.getStamp(stampNid);
        boolean allowed = this.allowedStates.contains(State.fromConceptNid(stamp.stateNid()));
        stampIsAllowedState.put(stampNid, allowed);
        return allowed;
    }

    /**
     * Gets the latest (committed only) stamp sequences as a sorted set in an array.
     *
     * @param stampNids the stamp sequence stream
     * @return the latest stamp sequences as a sorted set in an array
     */
    public long[] getLatestCommittedStampNidsAsSet(long[] stampNids) {
        MutableLongSet stampsForPosition = LongSets.mutable.empty();
        for (long stampToCompare : stampNids) {
            handleStamp(stampsForPosition, stampToCompare, false);
        }
        return getResults(stampsForPosition);
    }

    /**
     * Computes the latest version of a semantic during pattern iteration, empty when
     * the nid is not a semantic of the pattern. A version-iteration path: versions
     * stamped in {@link DefaultsTemplateTerm#DEFAULTS_AND_TEMPLATES_MODULE} are
     * excluded (IKE-Network/ike-issues#886).
     *
     * @param nid        the candidate semantic nid
     * @param patternNid the pattern the semantic must belong to
     * @param <V>        the type of EntityVersion
     * @return the latest non-defaults version, or empty
     */
    private <V extends EntityVersion> Latest<V> latestIfSemanticOfPattern(long nid, long patternNid) {

        EntityHandle handle = EntityHandle.get(nid);
        if (handle.isPresent() && handle.isSemantic()) {
            SemanticEntity semantic = handle.expectSemantic();
            if (semantic.patternNid() == patternNid) {
                return (Latest<V>) latest(semantic, true);
            }
        }
        return Latest.empty();
    }

    public static class CacheProvider implements CachingService {
        // TODO: this has implicit assumption that no one will hold on to a calculator... Should we be defensive?
        @Override
        public void reset() {
            SINGLETONS.invalidateAll();
        }
    }

    private static class VersionWithDistance<V extends EntityVersion> implements Comparable<VersionWithDistance> {
        final BigInteger computedDistance;
        final V version;

        public VersionWithDistance(V version) {
            this.version = version;
            this.computedDistance = getDistance(StampPositionRecord.make(version.stamp().time(), version.stamp().pathNid()));
        }

        /**
         * By distance, then by stamp: two versions at one distance, as two uncommitted
         * versions on one path are, are distinct, and a sorted set must keep both.
         */
        @Override
        public int compareTo(VersionWithDistance o) {
            int byDistance = this.computedDistance.compareTo(o.computedDistance);
            if (byDistance != 0) {
                return byDistance;
            }
            return Long.compare(this.version.stampNid(), o.version.stampNid());
        }
    }

    /**
     * The Class Segment.
     */
    private class Segment {
        /**
         * Each segment gets it's own sequence which gets greater the further
         * prior to the position of the relative position computer.
         */
        int segmentSequence;

        /**
         * The pathConceptNid of this segment. Each ancestor path to the
         * position of the computer gets it's own segment.
         */
        long pathConceptNid;

        /**
         * The end time of the position of the relative position computer. stamps
         * with times after the end time are not part of the path.
         */
        long endTime;

        /**
         * The preceding segments.
         */
        ConcurrentSkipListSet<Integer> precedingSegments;

        /**
         * Instantiates a new segment.
         *
         * @param segmentSequence   the segment sequence
         * @param pathConceptNid    the path Concept nid
         * @param endTime           the end time
         * @param precedingSegments the preceding segments
         */
        private Segment(int segmentSequence, long pathConceptNid, long endTime, ConcurrentSkipListSet<Integer> precedingSegments) {
            this.segmentSequence = segmentSequence;
            this.pathConceptNid = pathConceptNid;
            this.endTime = endTime;
            this.precedingSegments = precedingSegments.clone();
        }

        /**
         * To string.
         *
         * @return the string
         */
        @Override
        public String toString() {
            return "Segment{" + this.segmentSequence + ", pathConcept=" + PrimitiveData.text(this.pathConceptNid) + "<" + this.pathConceptNid + ">, endTime=" +
                    this.endTime + ", precedingSegments=" + this.precedingSegments + '}';
        }

        /**
         * Contains position.
         *
         * @param pathConceptNid   the path Concept nid
         * @param moduleConceptNid the module Concept nid
         * @param time             the time
         * @return true, if successful
         */
        private boolean containsPosition(long pathConceptNid, long moduleConceptNid, long time) {
            if (StampCalculatorWithCache.this.filter.moduleNids().isEmpty() ||
                    StampCalculatorWithCache.this.filter.moduleNids().contains(moduleConceptNid)) {
                if (StampCalculatorWithCache.this.filter.excludedModuleNids().isEmpty() ||
                        !StampCalculatorWithCache.this.filter.excludedModuleNids().contains(moduleConceptNid)) {
                    if ((this.pathConceptNid == pathConceptNid)) {
                        return time <= this.endTime;
                    }
                }
            }

            return false;
        }
    }

}

