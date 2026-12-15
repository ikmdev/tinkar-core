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
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.util.io.FileUtil;
import dev.ikm.tinkar.entity.ConceptRecord;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.SemanticRecord;
import dev.ikm.tinkar.entity.SemanticVersionRecord;
import dev.ikm.tinkar.entity.StampEntity;
import dev.ikm.tinkar.entity.transaction.Transaction;
import dev.ikm.tinkar.fixtures.ForkedJvm;
import dev.ikm.tinkar.fixtures.TestConstants;
import dev.ikm.tinkar.fixtures.TestTags;
import dev.ikm.tinkar.integration.helper.DataStore;
import dev.ikm.tinkar.integration.helper.TestHelper;
import dev.ikm.tinkar.terms.EntityBinding;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.State;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.Properties;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A store starts though a transaction record has a version whose STAMP the store does not hold
 * (IKE-Network/ike-issues#1479). Such a version is damage: on 2026-12-13 an upgrade's check loaded a
 * change set whose transaction record named a STAMP only a refused change set carried, and the
 * new store then failed to start in {@code TransactionRecords.open}. The version is not read, so
 * the transaction is rebuilt from its other versions. Each store lifetime runs in a JVM of its own.
 */
@Tag(TestTags.STAGED)
class MissingStampTransactionRecordIT {

    private static final File WORK = TestConstants.createFilePathInTargetFromClassName.apply(MissingStampTransactionRecordIT.class);
    private static final String STORE = "store";

    static final UUID PENDING_CONCEPT = UUID.nameUUIDFromBytes("missing-stamp-record-pending-concept".getBytes());
    static final UUID MISSING_STAMP = UUID.nameUUIDFromBytes("missing-stamp-record-stamp-never-written".getBytes());

    @Test
    void aStoreStartsThoughARecordVersionNamesAStampItDoesNotHold() {
        FileUtil.recursiveDelete(WORK);
        assertTrue(WORK.mkdirs(), "Could not create " + WORK);
        Properties in = new Properties();
        in.setProperty(STORE, new File(WORK, "store").getPath());

        Properties written = ForkedJvm.run(Write.class, in);
        assertEquals("true", written.getProperty("damaged"), "the record has a version under a STAMP the store does not hold");

        Properties reopened = ForkedJvm.run(Reopen.class, written);
        assertEquals("true", reopened.getProperty("started"), "the store starts");
        assertEquals("true", reopened.getProperty("pending.rebuilt"), "the open transaction is rebuilt from its other versions");
        assertEquals("A pending edit", reopened.getProperty("pending.name"));
    }

    /** Writes a pending transaction, adds a version under a missing STAMP to its record, and stops the store. */
    static class Write implements ForkedJvm.Stage {
        @Override
        public void run(Properties in, Properties out) {
            out.putAll(in);
            TestHelper.startDataBase(DataStore.SPINED_ARRAY_STORE, new File(in.getProperty(STORE)));
            try {
                TestHelper.loadDataFile(TestConstants.PB_STARTER_DATA_REASONED);

                Transaction pending = Transaction.make("A pending edit");
                StampEntity<?> stamp = pending.getStamp(State.ACTIVE, KernelConcept.USER,
                        KernelConcept.PRIMORDIAL_MODULE, KernelConcept.DEVELOPMENT_PATH);
                ConceptRecord concept = ConceptRecord.build(PENDING_CONCEPT, stamp.lastVersion());
                pending.addComponent(concept);
                EntityService.get().putEntity(concept);
                out.setProperty("pending.uuid", pending.transactionUuid().toString());

                // A nid for a STAMP, and no record: what a change set refused after its table was
                // registered leaves, and what a later change set naming that STAMP then wrote under.
                long missingStampNid = PrimitiveData.getEntityKey(EntityBinding.Stamp.pattern().publicId(),
                        PublicIds.of(MISSING_STAMP)).nid();
                SemanticRecord record = (SemanticRecord) EntityHandle.get(PublicIds.of(pending.transactionUuid())).expectSemantic();
                SemanticVersionRecord latest = record.versions().getLast();
                EntityService.get().putEntity(record.with(new SemanticVersionRecord(record, missingStampNid, latest.fieldValues())).build());
                SemanticRecord damaged = (SemanticRecord) EntityHandle.get(record.nid()).expectSemantic();
                out.setProperty("damaged", Boolean.toString(damaged.versions().anySatisfy(version -> version.stampNid() == missingStampNid)
                        && EntityService.get().getStampFast(missingStampNid) == null));
            } finally {
                TestHelper.stopDatabase();
            }
        }
    }

    /** Reopens the store. */
    static class Reopen implements ForkedJvm.Stage {
        @Override
        public void run(Properties in, Properties out) {
            out.putAll(in);
            TestHelper.reopenDataBase(DataStore.SPINED_ARRAY_STORE, new File(in.getProperty(STORE)));
            try {
                out.setProperty("started", "true");
                Transaction pending = Transaction.forUuid(UUID.fromString(in.getProperty("pending.uuid"))).orElse(null);
                out.setProperty("pending.rebuilt", Boolean.toString(pending != null));
                if (pending != null) {
                    out.setProperty("pending.name", pending.getTransactionName());
                }
            } finally {
                TestHelper.stopDatabase();
            }
        }
    }
}
