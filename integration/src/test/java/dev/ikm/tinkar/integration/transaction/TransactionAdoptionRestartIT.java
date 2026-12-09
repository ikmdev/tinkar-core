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
package dev.ikm.tinkar.integration.transaction;

import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.util.io.FileUtil;
import dev.ikm.tinkar.entity.ConceptRecord;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.EntityVersion;
import dev.ikm.tinkar.entity.StampEntity;
import dev.ikm.tinkar.entity.transaction.PendingWork;
import dev.ikm.tinkar.entity.transaction.Transaction;
import dev.ikm.tinkar.fixtures.ForkedJvm;
import dev.ikm.tinkar.fixtures.TestConstants;
import dev.ikm.tinkar.fixtures.TestTags;
import dev.ikm.tinkar.integration.helper.DataStore;
import dev.ikm.tinkar.integration.helper.TestHelper;
import dev.ikm.tinkar.terms.ConceptFacade;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.State;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pending work whose transaction left no record gets an owner when the store opens. Its
 * uncommitted stamps would otherwise belong to no transaction: nothing could publish or discard
 * them, and an editor would refuse their components. A knowledge base's extension brings such
 * work when its change set carries a session's pending versions without the session's record; a
 * load phase writes it too, since it keeps no record, and that is how it is made here.
 *
 * <p>When the store opens, after open transactions are rebuilt from their records, the uncommitted
 * stamps no transaction owns are taken into a transaction for each author, module and path. It
 * lists the components, owns their versions, keeps no record, and is made again with the same
 * identity at every start until its work is published or discarded; a writer continuing it lands
 * on the pending version's own stamp. Publishing sets the time and keeps the author; discarding
 * cancels. A transaction rebuilt from its record is not adopted twice. Each store lifetime runs in
 * a JVM of its own.
 */
@Tag(TestTags.STAGED)
class TransactionAdoptionRestartIT {

    private static final File WORK = TestConstants.createFilePathInTargetFromClassName.apply(TransactionAdoptionRestartIT.class);
    private static final String STORE = "store";

    static final UUID TO_PUBLISH_FIRST = UUID.nameUUIDFromBytes("adoption-to-publish-first".getBytes());
    static final UUID TO_PUBLISH_SECOND = UUID.nameUUIDFromBytes("adoption-to-publish-second".getBytes());
    static final UUID TO_DISCARD = UUID.nameUUIDFromBytes("adoption-to-discard".getBytes());
    static final UUID RECORDED = UUID.nameUUIDFromBytes("adoption-recorded".getBytes());

    @Test
    void pendingWorkWithNoRecordIsAdoptedAtEveryStartUntilPublishedOrDiscarded() {
        FileUtil.recursiveDelete(WORK);
        assertTrue(WORK.mkdirs(), "Could not create " + WORK);
        Properties in = new Properties();
        in.setProperty(STORE, new File(WORK, "store").getPath());

        Properties written = ForkedJvm.run(Write.class, in);
        assertEquals("false", written.getProperty("unrecorded.recorded"), "a load phase keeps no record");
        assertEquals("true", written.getProperty("recorded.recorded"), "an ordinary pending transaction keeps one");
        assertEquals("3", written.getProperty("pending.stamps"), "pending work: one stamp per transaction and module");
        assertEquals("true", written.getProperty("pending.overlay.found"),
                "a filter by module finds its one stamp, with the component written under it");

        Properties opened = ForkedJvm.run(Open.class, written);
        assertEquals("2", opened.getProperty("adopted.count"),
                "one adopted transaction for each author, module and path with unowned pending work");
        assertEquals(Transaction.ADOPTED_NAME, opened.getProperty("publish.name"));
        assertEquals("true", opened.getProperty("publish.lists.both"), "it lists both components written under its stamp");
        assertEquals("true", opened.getProperty("publish.owns.versions"), "it owns their pending versions");
        assertEquals("true", opened.getProperty("publish.leaves.discard"),
                "it does not list a component of another module");
        assertEquals("true", opened.getProperty("publish.versions.uncommitted"), "adopting cancels nothing");
        assertEquals("true", opened.getProperty("recorded.rebuilt.not.adopted"),
                "a transaction rebuilt from its record is not adopted again");
        assertEquals("true", opened.getProperty("publish.continued"),
                "a writer under the pending version's tuple continues the adopted transaction");
        assertEquals("true", opened.getProperty("publish.same.stamp"),
                "and lands on the pending version's own stamp, not a second one");
        assertEquals("true", opened.getProperty("open.lists.adopted"), "the open transactions include it, for review");
        assertEquals("false", opened.getProperty("publish.recorded"), "an adopted transaction keeps no record");

        Properties reopened = ForkedJvm.run(Reopen.class, opened);
        assertEquals(opened.getProperty("publish.uuid"), reopened.getProperty("publish.uuid"),
                "the adopted transaction is made again with the same identity");
        assertEquals(opened.getProperty("discard.uuid"), reopened.getProperty("discard.uuid"));
        assertEquals("1", reopened.getProperty("publish.committed.stamps"), "publishing commits its one stamp");
        assertEquals("1", reopened.getProperty("discard.cancelled.stamps"), "discarding cancels its one stamp");

        Properties settled = ForkedJvm.run(Settled.class, reopened);
        assertEquals("0", settled.getProperty("adopted.count"), "once settled, nothing is adopted");
        assertEquals("1", settled.getProperty("pending.stamps"),
                "the published and the discarded stamps are no longer pending; the recorded one still is");
        assertEquals("true", settled.getProperty("publish.versions.committed"), "the published versions stay committed");
        assertNotEquals(Long.toString(Long.MAX_VALUE), settled.getProperty("publish.time"), "publishing set the time");
        assertEquals(KernelConcept.USER.publicId().asUuidList().toString(), settled.getProperty("publish.author"),
                "publishing kept the author");
        assertEquals("true", settled.getProperty("discard.cancelled"), "the discarded version's stamp is cancelled");
    }

    /** Writes pending work in a load phase, which keeps no record, and an ordinary pending transaction. */
    static class Write implements ForkedJvm.Stage {
        @Override
        public void run(Properties in, Properties out) {
            out.putAll(in);
            TestHelper.startDataBase(DataStore.SPINED_ARRAY_STORE, new File(in.getProperty(STORE)));
            try {
                TestHelper.loadDataFile(TestConstants.PB_STARTER_DATA_REASONED);

                Transaction unrecorded = Transaction.make("Written in a load phase");
                EntityService.get().beginLoadPhase();
                try {
                    write(unrecorded, KernelConcept.PRIMORDIAL_MODULE, TO_PUBLISH_FIRST);
                    write(unrecorded, KernelConcept.PRIMORDIAL_MODULE, TO_PUBLISH_SECOND);
                    write(unrecorded, KernelConcept.SOLOR_OVERLAY_MODULE, TO_DISCARD);
                } finally {
                    EntityService.get().endLoadPhase();
                }
                out.setProperty("unrecorded.recorded", Boolean.toString(unrecorded.recorded()));

                Transaction recorded = Transaction.make("A recorded pending edit");
                write(recorded, KernelConcept.PRIMORDIAL_MODULE, RECORDED);
                out.setProperty("recorded.uuid", recorded.transactionUuid().toString());
                out.setProperty("recorded.recorded", Boolean.toString(recorded.recorded()));

                out.setProperty("pending.stamps", Integer.toString(pendingStamps()));
                List<PendingWork.Pending> overlay = PendingWork.find(EntityService.get(),
                        stamp -> stamp.moduleNid() == KernelConcept.SOLOR_OVERLAY_MODULE.nid());
                out.setProperty("pending.overlay.found", Boolean.toString(overlay.size() == 1
                        && java.util.Arrays.equals(overlay.getFirst().componentNids(), new long[]{nid(TO_DISCARD)})));
            } finally {
                TestHelper.stopDatabase();
            }
        }

        private static void write(Transaction transaction, ConceptFacade module, UUID concept) {
            StampEntity<?> stamp = transaction.getStamp(State.ACTIVE, KernelConcept.USER, module, KernelConcept.DEVELOPMENT_PATH);
            ConceptRecord record = ConceptRecord.build(concept, stamp.lastVersion());
            transaction.addComponent(record);
            EntityService.get().putEntity(record);
        }
    }

    /** Opens the store: the unowned pending work is adopted; a writer continues it. Nothing is ended. */
    static class Open implements ForkedJvm.Stage {
        @Override
        public void run(Properties in, Properties out) {
            out.putAll(in);
            TestHelper.reopenDataBase(DataStore.SPINED_ARRAY_STORE, new File(in.getProperty(STORE)));
            try {
                List<Transaction> adopted = adopted();
                out.setProperty("adopted.count", Integer.toString(adopted.size()));
                Transaction publish = owner(TO_PUBLISH_FIRST);
                Transaction discard = owner(TO_DISCARD);
                out.setProperty("publish.uuid", publish.transactionUuid().toString());
                out.setProperty("discard.uuid", discard.transactionUuid().toString());
                out.setProperty("publish.name", publish.getTransactionName());
                out.setProperty("publish.lists.both", Boolean.toString(
                        lists(publish, nid(TO_PUBLISH_FIRST)) && lists(publish, nid(TO_PUBLISH_SECOND))));
                out.setProperty("publish.owns.versions", Boolean.toString(
                        Transaction.forVersion(pending(TO_PUBLISH_FIRST)).filter(publish::equals).isPresent()
                                && Transaction.forVersion(pending(TO_PUBLISH_SECOND)).filter(publish::equals).isPresent()));
                out.setProperty("publish.leaves.discard", Boolean.toString(!lists(publish, nid(TO_DISCARD))));
                out.setProperty("publish.versions.uncommitted", Boolean.toString(
                        pending(TO_PUBLISH_FIRST).uncommitted() && pending(TO_DISCARD).uncommitted()));
                Transaction recorded = Transaction.forUuid(UUID.fromString(in.getProperty("recorded.uuid"))).orElseThrow();
                out.setProperty("recorded.rebuilt.not.adopted", Boolean.toString(!recorded.adopted()
                        && Transaction.forVersion(pending(RECORDED)).filter(recorded::equals).isPresent()
                        && adopted.stream().noneMatch(transaction -> lists(transaction, nid(RECORDED)))));

                long nid = nid(TO_PUBLISH_FIRST);
                Transaction continued = Transaction.rebuiltOwnerOfPendingVersion(nid, State.ACTIVE, KernelConcept.USER.nid(),
                        KernelConcept.PRIMORDIAL_MODULE.nid(), KernelConcept.DEVELOPMENT_PATH.nid()).orElse(null);
                out.setProperty("publish.continued", Boolean.toString(continued == publish));
                StampEntity<?> stamp = publish.getStamp(State.ACTIVE, KernelConcept.USER, KernelConcept.PRIMORDIAL_MODULE,
                        KernelConcept.DEVELOPMENT_PATH);
                out.setProperty("publish.same.stamp", Boolean.toString(stamp.nid() == pending(TO_PUBLISH_FIRST).stampNid()));
                out.setProperty("open.lists.adopted", Boolean.toString(Transaction.openTransactions().contains(publish)));
                out.setProperty("publish.recorded", Boolean.toString(publish.recorded()));
            } finally {
                TestHelper.stopDatabase();
            }
        }
    }

    /** Opens the store again: the same transactions are adopted; one is published, one discarded. */
    static class Reopen implements ForkedJvm.Stage {
        @Override
        public void run(Properties in, Properties out) {
            out.putAll(in);
            TestHelper.reopenDataBase(DataStore.SPINED_ARRAY_STORE, new File(in.getProperty(STORE)));
            try {
                Transaction publish = owner(TO_PUBLISH_FIRST);
                Transaction discard = owner(TO_DISCARD);
                out.setProperty("publish.uuid", publish.transactionUuid().toString());
                out.setProperty("discard.uuid", discard.transactionUuid().toString());
                out.setProperty("publish.committed.stamps", Integer.toString(publish.commit()));
                out.setProperty("discard.cancelled.stamps", Integer.toString(discard.cancel()));
            } finally {
                TestHelper.stopDatabase();
            }
        }
    }

    /** Opens the store once more: the settled work stays settled. */
    static class Settled implements ForkedJvm.Stage {
        @Override
        public void run(Properties in, Properties out) {
            out.putAll(in);
            TestHelper.reopenDataBase(DataStore.SPINED_ARRAY_STORE, new File(in.getProperty(STORE)));
            try {
                out.setProperty("adopted.count", Integer.toString(adopted().size()));
                out.setProperty("pending.stamps", Integer.toString(pendingStamps()));
                EntityVersion first = only(TO_PUBLISH_FIRST);
                out.setProperty("publish.versions.committed", Boolean.toString(first.committed() && only(TO_PUBLISH_SECOND).committed()));
                out.setProperty("publish.time", Long.toString(first.stamp().time()));
                out.setProperty("publish.author", first.stamp().author().publicId().asUuidList().toString());
                // A cancelled version is withdrawn when its record is read, or kept under its cancelled stamp.
                Object[] discarded = EntityHandle.get(PublicIds.of(TO_DISCARD)).expectConcept().versions().toArray();
                out.setProperty("discard.cancelled", Boolean.toString(discarded.length == 0
                        || (discarded.length == 1 && ((EntityVersion) discarded[0]).stamp().time() == Long.MIN_VALUE
                        && ((EntityVersion) discarded[0]).stamp().state() == State.CANCELED)));
            } finally {
                TestHelper.stopDatabase();
            }
        }
    }

    /** The uncommitted stamps of the test's author: the starter data's are not counted. */
    private static int pendingStamps() {
        return PendingWork.find(EntityService.get(), stamp -> stamp.authorNid() == KernelConcept.USER.nid()).size();
    }

    private static List<Transaction> adopted() {
        return Transaction.openTransactions().stream().filter(Transaction::adopted).toList();
    }

    private static Transaction owner(UUID concept) {
        return Transaction.forVersion(pending(concept)).filter(Transaction::adopted).orElseThrow(
                () -> new AssertionError("No adopted transaction owns the pending version of " + concept));
    }

    private static long nid(UUID concept) {
        return EntityHandle.get(PublicIds.of(concept)).expectConcept().nid();
    }

    private static EntityVersion pending(UUID concept) {
        return only(concept);
    }

    private static EntityVersion only(UUID concept) {
        Object[] versions = EntityHandle.get(PublicIds.of(concept)).expectConcept().versions().toArray();
        assertEquals(1, versions.length, "one version of " + concept);
        return (EntityVersion) versions[0];
    }

    private static boolean lists(Transaction transaction, long nid) {
        boolean[] found = new boolean[1];
        transaction.forEachComponentInTransaction(componentNid -> found[0] |= componentNid == nid);
        return found[0];
    }
}
