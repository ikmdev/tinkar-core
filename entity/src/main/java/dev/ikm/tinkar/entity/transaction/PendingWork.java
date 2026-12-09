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
package dev.ikm.tinkar.entity.transaction;

import dev.ikm.tinkar.common.service.internal.EntityStore;
import dev.ikm.tinkar.common.sets.ConcurrentHashSet;
import dev.ikm.tinkar.entity.Entity;
import dev.ikm.tinkar.entity.EntityRecordFactory;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.EntityVersion;
import dev.ikm.tinkar.entity.StampEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The pending work in the open store: each uncommitted stamp (time {@link Long#MAX_VALUE}, with no
 * committed version) and the components that have a version under it. Work stays pending until a
 * person publishes (commits) or discards (cancels) it, across restarts. Asked when a store opens,
 * to give pending work no transaction owns an owner ({@link Transaction#adoptUnowned}), and by a
 * change-set merge, which refuses to ship pending work as content.
 *
 * <p>Finding the stamps reads only the stamps. Finding their components takes one pass over the
 * store, made only when a stamp is found.
 */
public final class PendingWork {

    private PendingWork() {
    }

    /**
     * One uncommitted stamp and what is written under it.
     *
     * @param stamp         the uncommitted stamp
     * @param componentNids the components with a version under it, in nid order; none when nothing is
     */
    public record Pending(StampEntity<?> stamp, long[] componentNids) {
    }

    /**
     * The uncommitted stamps the filter accepts, each with the components that have a version under
     * it, in the order of the stamps' least UUIDs.
     *
     * @param entities the entity service of the open store
     * @param accept   which uncommitted stamps to report
     * @return the pending work; empty when there is none
     */
    public static List<Pending> find(EntityService entities, Predicate<StampEntity<?>> accept) {
        ConcurrentLinkedQueue<StampEntity<?>> found = new ConcurrentLinkedQueue<>();
        forEachUncommittedStamp(entities, stamp -> {
            if (accept.test(stamp)) {
                found.add(stamp);
            }
        });
        if (found.isEmpty()) {
            return List.of();
        }
        // Read concurrently by the pass below, and written only before it.
        Map<Long, ConcurrentHashSet<Long>> components = new HashMap<>();
        found.forEach(stamp -> components.put(stamp.nid(), new ConcurrentHashSet<>()));
        EntityStore.current().forEachParallel((bytes, nid) -> {
            if (bytes == null || bytes.length == 0
                    || !(EntityRecordFactory.make(bytes) instanceof Entity<?> entity)
                    || entity instanceof StampEntity<?>) {
                return;
            }
            for (Object object : entity.versions()) {
                ConcurrentHashSet<Long> written = components.get(((EntityVersion) object).stampNid());
                if (written != null) {
                    written.add(nid);
                }
            }
        });
        List<StampEntity<?>> stamps = new ArrayList<>(found);
        stamps.sort(Comparator.comparing(stamp -> stamp.publicId().leastUuid()));
        List<Pending> pending = new ArrayList<>(stamps.size());
        for (StampEntity<?> stamp : stamps) {
            long[] nids = components.get(stamp.nid()).stream().mapToLong(Long::longValue).sorted().toArray();
            pending.add(new Pending(stamp, nids));
        }
        return pending;
    }

    /**
     * Gives each uncommitted stamp in the open store to the action, reading only the stamps.
     *
     * @param entities the entity service of the open store
     * @param action   receives each uncommitted stamp; may be called from several threads at once
     */
    public static void forEachUncommittedStamp(EntityService entities, Consumer<StampEntity<?>> action) {
        EntityStore.current().forEachStampNid(stampNid -> {
            StampEntity<?> stamp = entities.getStampFast(stampNid);
            if (stamp != null && uncommitted(stamp)) {
                action.accept(stamp);
            }
        });
    }

    /**
     * @param stamp a stamp
     * @return whether it is uncommitted: its latest version has the uncommitted time, which a
     *         committed version, beside it once a commit has set the time, supersedes
     */
    public static boolean uncommitted(StampEntity<?> stamp) {
        return stamp.lastVersion() != null && stamp.time() == Long.MAX_VALUE;
    }
}
