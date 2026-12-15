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
package dev.ikm.tinkar.integration.changeSet;

import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.entity.ConceptEntityVersion;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.changeset.ChangeSetFormat;
import dev.ikm.tinkar.entity.changeset.ChangeSetWriter;
import dev.ikm.tinkar.entity.changeset.ComponentTable;
import dev.ikm.tinkar.fixtures.StarterDataEphemeralProvider;
import dev.ikm.tinkar.importer.registry.ChangeSetLoad;
import dev.ikm.tinkar.importer.registry.Registry;
import dev.ikm.tinkar.schema.ConceptChronology;
import dev.ikm.tinkar.schema.ConceptVersion;
import dev.ikm.tinkar.schema.PublicId;
import dev.ikm.tinkar.schema.StampChronology;
import dev.ikm.tinkar.schema.StampVersion;
import dev.ikm.tinkar.schema.TinkarMsg;
import dev.ikm.tinkar.terms.EntityBinding;
import dev.ikm.tinkar.terms.EntityFacade;
import dev.ikm.tinkar.terms.KernelConcept;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A change set that names a STAMP it does not carry is loaded only once the store holds that STAMP;
 * until then it is refused before any of its records is written. Loaded without it, its versions
 * would name a STAMP the store does not hold, and a store with such a version did not start
 * (IKE-Network/ike-issues#1479: an upgrade's check of 2026-12-13 loaded a change set whose
 * transaction record named a STAMP only a refused change set carried, and the new store then failed
 * at its next start). Against the starter set in a memory-only 64-bit store, with format-3 change
 * sets written by hand.
 */
@ExtendWith(StarterDataEphemeralProvider.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MissingStampChangeSetLoadIT {

    /** Table sequences every file below shares: the three binding patterns. */
    private static final int PATTERN_PATTERN = 1;
    private static final int STAMP_PATTERN = 2;
    private static final int CONCEPT_PATTERN = 3;

    @TempDir
    Path dir;

    @Test
    void aFileNamingAStampNoFileCarriesIsRefusedAndWritesNothing() throws IOException {
        UUID stamp = uuid("nobody carries this stamp");
        UUID concept = uuid("a concept under a stamp nobody carries");
        Path names = namesStamp(dir.resolve("names a stamp nobody carries ike-cs.zip"), stamp, concept);

        ChangeSetLoad.Report report = ChangeSetLoad.load(dir, List.of(names), ChangeSetLoad.Progress.NONE);

        assertEquals(ChangeSetLoad.Outcome.REFUSED, outcome(report, names), report.markdown());
        assertTrue(reason(report, names).contains("names STAMP " + stamp), report.markdown());
        assertTrue(EntityHandle.get(PublicIds.of(concept)).entity().isEmpty(), "none of its records is in the store");
        assertFalse(Registry.loadedChecksums().contains(Registry.checksum(names)), "a refused file is not registered");
    }

    /**
     * The upgrade of 2026-12-13: a file carrying a STAMP is refused for another component, after its table
     * registered the STAMP's nid; a later file naming that STAMP must not take the nid for the STAMP.
     */
    @Test
    void aStampARefusedFileRegisteredButNeverWroteDoesNotCount() throws IOException {
        UUID stamp = uuid("carried only by a refused file");
        UUID carried = uuid("a concept in the refused file");
        UUID named = uuid("a concept under the refused file's stamp");
        Path refused = carriesStamp(dir.resolve("a carries the stamp, refused ike-cs.zip"), stamp, carried,
                uuid("a component no file carries"));
        Path names = namesStamp(dir.resolve("b names the stamp ike-cs.zip"), stamp, named);

        ChangeSetLoad.Report report = ChangeSetLoad.load(dir, List.of(refused, names), ChangeSetLoad.Progress.NONE);

        assertEquals(ChangeSetLoad.Outcome.REFUSED, outcome(report, refused), report.markdown());
        assertEquals(ChangeSetLoad.Outcome.REFUSED, outcome(report, names), report.markdown());
        assertTrue(reason(report, names).contains("names STAMP " + stamp), report.markdown());
        assertTrue(EntityHandle.get(PublicIds.of(named)).entity().isEmpty(), "the naming file wrote nothing");
    }

    @Test
    void aFileNamingAStampALaterFileCarriesLoadsAfterTheRest() throws IOException {
        UUID stamp = uuid("carried by a later file");
        UUID carried = uuid("a concept in the later file");
        UUID named = uuid("a concept under the later file's stamp");
        Path names = namesStamp(dir.resolve("c names the stamp ike-cs.zip"), stamp, named);
        Path carries = carriesStamp(dir.resolve("d carries the stamp ike-cs.zip"), stamp, carried, null);

        ChangeSetLoad.Report report = ChangeSetLoad.load(dir, List.of(names, carries), ChangeSetLoad.Progress.NONE);

        assertTrue(report.clean(), report.markdown());
        assertEquals(ChangeSetLoad.Outcome.LOADED, outcome(report, carries));
        assertEquals(ChangeSetLoad.Outcome.LOADED_AFTER_RETRY, outcome(report, names));
        assertTrue(reason(report, names).contains("names STAMP " + stamp), "its first refusal: " + report.markdown());
        for (Object version : EntityHandle.get(PublicIds.of(named)).expectConcept().versions()) {
            assertNotNull(EntityService.get().getStampFast(((ConceptEntityVersion) version).stampNid()),
                    "each version's STAMP is in the store");
        }
    }

    private static UUID uuid(String name) {
        return UUID.nameUUIDFromBytes(("missing-stamp-load " + name).getBytes(StandardCharsets.UTF_8));
    }

    private static ChangeSetLoad.Outcome outcome(ChangeSetLoad.Report report, Path file) {
        return result(report, file).outcome();
    }

    private static String reason(ChangeSetLoad.Report report, Path file) {
        return result(report, file).reason().orElseThrow(() -> new AssertionError("no reason for " + file + "\n" + report.markdown()));
    }

    private static ChangeSetLoad.Result result(ChangeSetLoad.Report report, Path file) {
        return report.results().stream().filter(result -> result.file().equals(file)).findFirst()
                .orElseThrow(() -> new AssertionError(file + " has no result in\n" + report.markdown()));
    }

    // ── Format-3 change sets by hand ──────────────────────────────────────────────────────

    /** A row of a component table: the table sequence of its pattern, and its public id. */
    private record Row(int patternSequence, dev.ikm.tinkar.common.id.PublicId id) {
    }

    private static PublicId sequence(int sequence) {
        return PublicId.newBuilder().setSequence(sequence).build();
    }

    private static List<Row> bindings() {
        return new ArrayList<>(List.of(
                new Row(PATTERN_PATTERN, EntityBinding.Pattern.pattern().publicId()),
                new Row(PATTERN_PATTERN, EntityBinding.Stamp.pattern().publicId()),
                new Row(PATTERN_PATTERN, EntityBinding.Concept.pattern().publicId())));
    }

    private static Row concept(EntityFacade concept) {
        return new Row(CONCEPT_PATTERN, concept.publicId());
    }

    /**
     * A file carrying {@code stamp} and a concept under it, and, when {@code nobodyCarries} is given, naming a
     * component no file carries, listed after the STAMP so the STAMP's nid is registered before the refusal.
     */
    private Path carriesStamp(Path file, UUID stamp, UUID concept, UUID nobodyCarries) throws IOException {
        List<Row> table = bindings();
        table.add(new Row(STAMP_PATTERN, PublicIds.of(stamp)));       // 4
        table.add(new Row(CONCEPT_PATTERN, PublicIds.of(concept)));   // 5
        List<Row> references = new ArrayList<>(List.of(
                concept(KernelConcept.ACTIVE_STATE),                  // 6
                concept(KernelConcept.USER),                          // 7
                concept(KernelConcept.PRIMORDIAL_MODULE),             // 8
                concept(KernelConcept.DEVELOPMENT_PATH)));            // 9
        if (nobodyCarries != null) {
            references.add(new Row(0, PublicIds.of(nobodyCarries)));  // 10: names no pattern, so the store must hold it
        }
        TinkarMsg stampRecord = TinkarMsg.newBuilder().setStampChronology(StampChronology.newBuilder()
                .setPublicId(sequence(4))
                .setFirstStampVersion(StampVersion.newBuilder()
                        .setStatusPublicId(sequence(6))
                        .setAuthorPublicId(sequence(7))
                        .setModulePublicId(sequence(8))
                        .setPathPublicId(sequence(9))
                        .setTime(1_760_000_000_000L))).build();
        TinkarMsg conceptRecord = TinkarMsg.newBuilder().setConceptChronology(ConceptChronology.newBuilder()
                .setPublicId(sequence(5))
                .addConceptVersions(ConceptVersion.newBuilder().setStampChronologyPublicId(sequence(4)))).build();
        return write(file, table, references, List.of(stampRecord), List.of(conceptRecord));
    }

    /** A file carrying a concept whose one version is under {@code stamp}, which it names but does not carry. */
    private Path namesStamp(Path file, UUID stamp, UUID concept) throws IOException {
        List<Row> table = bindings();
        table.add(new Row(CONCEPT_PATTERN, PublicIds.of(concept)));   // 4
        List<Row> references = List.of(new Row(STAMP_PATTERN, PublicIds.of(stamp)));  // 5
        TinkarMsg conceptRecord = TinkarMsg.newBuilder().setConceptChronology(ConceptChronology.newBuilder()
                .setPublicId(sequence(4))
                .addConceptVersions(ConceptVersion.newBuilder().setStampChronologyPublicId(sequence(5)))).build();
        return write(file, table, references, List.of(), List.of(conceptRecord));
    }

    /** Writes the tables, a stamps entry when there are stamps, a concepts entry, and the manifest. */
    private Path write(Path file, List<Row> table, List<Row> references, List<TinkarMsg> stamps,
                       List<TinkarMsg> concepts) throws IOException {
        Path spools = Files.createTempDirectory(dir, "spools");
        List<ChangeSetWriter.Entry> entries = new ArrayList<>();
        long[] byKind = new long[4];
        int ordinal = 0;
        for (List<TinkarMsg> records : List.of(stamps, concepts)) {
            if (records.isEmpty()) {
                continue;
            }
            ordinal++;
            try (ChangeSetWriter.Spool spool = new ChangeSetWriter.Spool(spools, ordinal, records == stamps ? "stamps" : "concepts")) {
                for (TinkarMsg record : records) {
                    spool.write(record);
                    byKind[ChangeSetWriter.kindIndex(record)]++;
                }
                entries.add(spool.finish());
            }
        }
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new ZipEntry(ChangeSetFormat.COMPONENT_TABLE));
            try (ComponentTable.Writer writer = new ComponentTable.Writer(out)) {
                for (Row row : table) {
                    writer.add(row.patternSequence(), row.id(), false);
                }
            }
            out.closeEntry();
            for (ChangeSetWriter.Entry entry : entries) {
                ChangeSetWriter.store(out, entry);
            }
            out.putNextEntry(new ZipEntry(ChangeSetFormat.REFERENCE_TABLE));
            try (ComponentTable.Writer writer = new ComponentTable.Writer(out)) {
                for (Row row : references) {
                    writer.add(row.patternSequence(), row.id(), true);
                }
            }
            out.closeEntry();
            out.putNextEntry(new ZipEntry(ChangeSetFormat.MANIFEST));
            out.write(ChangeSetWriter.manifestContent(ChangeSetWriter.counts(byKind), entries,
                    table.size() + references.size(), "", false).getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        return file;
    }
}
