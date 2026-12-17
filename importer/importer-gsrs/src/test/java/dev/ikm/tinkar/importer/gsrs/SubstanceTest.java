/*
 * Copyright © 2026 IKE Network (support@ike.network)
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
package dev.ikm.tinkar.importer.gsrs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.util.uuid.UuidT5Generator;
import dev.ikm.tinkar.importer.ImportException;
import dev.ikm.tinkar.importer.gsrs.GsrsTerms.KnownSource;
import dev.ikm.tinkar.importer.gsrs.GsrsTerms.Shared;
import dev.ikm.tinkar.importer.gsrs.GsrsTerms.SharedPattern;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reading substance records, choosing the names written, and the identities minted for them. The
 * records are made up, in the shape the GSRS public dump holds them.
 */
class SubstanceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String UUID_TEXT = "0b9a3e55-6f0c-4c1d-9a3e-2d6c3f1e8a10";
    /** Per test: JUnit makes a new instance for each. */
    private int nameCount;

    @Test
    void readsAnApprovedSubstance() throws Exception {
        Substance substance = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","status":"approved",
                 "approvalID":"ABC123XYZ9","names":[%s,%s]}
                """.formatted(UUID_TEXT, name("EXAMPLE ACID, SODIUM SALT", "cn", false),
                name("EXAMPLE SODIUM", "of", true))));
        assertEquals(UUID.fromString(UUID_TEXT), substance.uuid());
        assertTrue(substance.primary());
        assertEquals("chemical", substance.substanceClass());
        assertEquals(Optional.of("ABC123XYZ9"), substance.unii());
        assertEquals(2, substance.names().size());
        assertEquals("EXAMPLE SODIUM", substance.name(), "the display name");
        assertTrue(substance.named());
        Substance.Name shown = substance.shown().orElseThrow();
        assertEquals("of", shown.type());
        assertEquals(List.of("en"), shown.languages());
        assertEquals(UUID.fromString("00000000-0000-4000-8000-000000000002"), shown.uuid());
    }

    @Test
    void fallsBackToTheFirstNameThenTheUniiThenTheUuid() throws Exception {
        Substance byFirst = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"protein","names":[%s,%s]}
                """.formatted(UUID_TEXT, name("FIRST", "cn", false), name("SECOND", "cn", false))));
        assertEquals("FIRST", byFirst.name());
        assertEquals(List.of("SECOND"), texts(byFirst.otherNames()), "the first is shown, so not repeated");

        Substance byUnii = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","approvalID":"ABC123XYZ9","names":[]}
                """.formatted(UUID_TEXT)));
        assertEquals("ABC123XYZ9", byUnii.name());
        assertFalse(byUnii.named());
        assertEquals(Optional.empty(), byUnii.shown());
        assertEquals(List.of(), byUnii.otherNames());

        Substance byUuid = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"concept","names":[]}
                """.formatted(UUID_TEXT)));
        assertEquals(UUID_TEXT, byUuid.name());
        assertEquals(Optional.empty(), byUuid.unii());
    }

    @Test
    void writesEveryOtherNameButCodesAndExactDuplicates() throws Exception {
        Substance substance = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","names":[%s,%s,%s,%s,%s,%s,%s,%s]}
                """.formatted(UUID_TEXT,
                name("FYTATE SODIUM", "cn", false),
                name("PHYTATE SODIUM", "of", true),
                name("PHYTATE SODIUM [USAN]", "cn", false),
                name("SODIUM PHYTATE", "of", false),
                name("RENCAL", "bn", false),
                name("SQ 9343", "cd", false),
                name("PHYTATE SODIUM", "cn", false),
                name("Sodium phytate", "cn", false))));
        assertEquals("PHYTATE SODIUM", substance.name());
        assertEquals(List.of("FYTATE SODIUM", "PHYTATE SODIUM [USAN]", "SODIUM PHYTATE", "RENCAL", "Sodium phytate"),
                texts(substance.otherNames()),
                "in record order; the code and the exact repeat of the shown name left out; case and"
                        + " bracketed sources kept");
        assertEquals(List.of("SQ 9343"), texts(substance.codeNames()));
    }

    @Test
    void showsACodeNameWhenGsrsShowsItByOne() throws Exception {
        Substance substance = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","names":[%s,%s]}
                """.formatted(UUID_TEXT, name("AB-1234", "cd", true), name("AB 1234", "cd", false))));
        assertEquals("AB-1234", substance.name(), "the display name, though a code");
        assertEquals(List.of(), substance.otherNames());
        assertEquals(List.of("AB 1234"), texts(substance.codeNames()), "only the code not shown");
        assertEquals(List.of("AB 1234"), texts(substance.codeNameIdentifiers()));
    }

    @Test
    void tellsNamesTaggedOtherThanEnglish() throws Exception {
        Substance substance = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","names":[
                 {"uuid":"00000000-0000-4000-8000-0000000000a1","name":"ACIDE","type":"cn","languages":["fr"]},
                 {"uuid":"00000000-0000-4000-8000-0000000000a2","name":"ACID","type":"cn","languages":["English"]},
                 {"uuid":"00000000-0000-4000-8000-0000000000a3","name":"ACIDUM"}]}
                """.formatted(UUID_TEXT)));
        assertEquals(List.of(true, false, false),
                substance.names().stream().map(Substance.Name::taggedOtherThanEnglish).toList());
        assertEquals("", substance.names().get(2).type(), "no type given");
        assertEquals(List.of(), substance.names().get(2).languages(), "no language given");
    }

    @Test
    void readsAnAlternativeDefinition() throws Exception {
        Substance alternative = Substance.of(record("""
                {"uuid":"%s","definitionType":"ALTERNATIVE","substanceClass":"protein","status":"alternative","names":[]}
                """.formatted(UUID_TEXT)));
        assertFalse(alternative.primary());
    }

    @Test
    void refusesAnIncompleteRecord() throws Exception {
        assertThrows(ImportException.class, () -> Substance.of(record("""
                {"definitionType":"PRIMARY","substanceClass":"chemical","names":[]}""")));
        assertThrows(ImportException.class, () -> Substance.of(record("""
                {"uuid":"not a uuid","definitionType":"PRIMARY","substanceClass":"chemical","names":[]}""")));
        assertThrows(ImportException.class, () -> Substance.of(record("""
                {"uuid":"%s","definitionType":"SECONDARY","substanceClass":"chemical","names":[]}
                """.formatted(UUID_TEXT))));
        assertThrows(ImportException.class, () -> Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","names":[]}""".formatted(UUID_TEXT))));
        assertThrows(ImportException.class, () -> Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical",
                 "names":[{"uuid":"00000000-0000-4000-8000-0000000000b1","displayName":true}]}
                """.formatted(UUID_TEXT))), "a name with no text");
        assertThrows(ImportException.class, () -> Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","names":[{"name":"NO UUID"}]}
                """.formatted(UUID_TEXT))), "a name with no uuid");
        assertThrows(ImportException.class, () -> Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical",
                 "names":[{"uuid":"not a uuid","name":"BAD UUID"}]}
                """.formatted(UUID_TEXT))), "a name whose uuid is not a UUID");
    }

    @Test
    void knowsEveryClassTheAugust2026ReleaseHolds() {
        for (String substanceClass : new String[]{"chemical", "structurallyDiverse", "protein", "concept", "mixture",
                "polymer", "nucleicAcid", "specifiedSubstanceG1"}) {
            assertTrue(Shared.ofSubstanceClass(substanceClass).isPresent(), substanceClass);
        }
        assertEquals(Optional.empty(), Shared.ofSubstanceClass("specifiedSubstanceG2"));
    }

    @Test
    void mintsIdentitiesInTheGsrsNamespace() {
        UUID urlNamespace = UUID.fromString("6ba7b811-9dad-11d1-80b4-00c04fd430c8");
        assertEquals(UUID.fromString(GsrsTerms.DEFAULT_NAMESPACE),
                UuidT5Generator.get(urlNamespace, "https://gsrs.ncats.nih.gov/"));
        UUID namespace = UUID.fromString(GsrsTerms.DEFAULT_NAMESPACE);
        UUID gsrsUuid = UUID.fromString(UUID_TEXT);
        assertEquals(GsrsTerms.substanceUuid(namespace, gsrsUuid), GsrsTerms.substanceUuid(namespace, gsrsUuid));
        assertFalse(GsrsTerms.substanceUuid(namespace, gsrsUuid).equals(gsrsUuid),
                "minted in the namespace, not GSRS's own UUID");
    }

    @Test
    void writesTheCodesThatIdentifyTheSubstanceAndCountsTheRest() throws Exception {
        // PHYTATE SODIUM's codes in the 2026-08-06 release, with made-up code UUIDs, plus a repeat
        // and a deprecated code.
        Substance substance = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","approvalID":"88496G1ERL",
                 "names":[%s],"codes":[%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s]}
                """.formatted(UUID_TEXT, name("PHYTATE SODIUM", "of", true),
                code("CAS", "7205-52-9", "PRIMARY", false),
                code("NCI_THESAURUS", "C87690", "PRIMARY", false),
                code("RXCUI", "9903", "PRIMARY", false),
                code("MERCK INDEX", "m8769", "PRIMARY", false),
                code("EVMPD", "SUB15319MIG", "PRIMARY", false),
                code("ChEMBL", "CHEMBL2005481", "PRIMARY", false),
                code("NCI_THESAURUS", "C360", "CONCEPT", false),
                code("FDA UNII", "88496G1ERL", "PRIMARY", false),
                code("EPA CompTox", "DTXSID60992770", "PRIMARY", false),
                code("DAILYMED", "88496G1ERL", "PRIMARY", false),
                code("SMS_ID", "100000159723", "PRIMARY", false),
                code("CAS", "7205-52-9", "PRIMARY", false),
                code("CAS", "14306-25-3", "PRIMARY", true))));
        assertEquals(13, substance.codes().size());
        assertEquals(List.of("CAS 7205-52-9", "NCI_THESAURUS C87690", "RXCUI 9903", "MERCK INDEX m8769",
                        "EVMPD SUB15319MIG", "ChEMBL CHEMBL2005481", "EPA CompTox DTXSID60992770",
                        "DAILYMED 88496G1ERL", "SMS_ID 100000159723"),
                substance.identifierCodes().stream().map(code -> code.system() + " " + code.code()).toList(),
                "in record order; DailyMed's code is the UNII's text, but in its own system, so kept");
        assertEquals(Map.of("type CONCEPT", 1L, "UNII, written from the approval ID", 1L, "deprecated", 1L,
                "repeat", 1L), substance.codesLeftOut());
        assertEquals(Optional.of("type CONCEPT"), substance.codes().get(6).leftOut(),
                "NCIt's Chelating Agent is a category PHYTATE SODIUM falls under, not its code");
    }

    @Test
    void writesEachCodeNameOnceAsAnIdentifier() throws Exception {
        Substance substance = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","names":[%s,%s,%s,%s]}
                """.formatted(UUID_TEXT, name("PHYTATE SODIUM", "of", true), name("SQ 9343", "cd", false),
                name("SQ-9343", "cd", false), name("SQ 9343", "cd", false))));
        assertEquals(3, substance.codeNames().size());
        assertEquals(List.of("SQ 9343", "SQ-9343"), texts(substance.codeNameIdentifiers()),
                "spelled differently, so both; the exact repeat once");
        assertEquals(List.of(), substance.codes(), "a record with no codes");
    }

    @Test
    void refusesAnIncompleteCode() {
        for (String bad : List.of(
                """
                {"uuid":"00000000-0000-4000-8000-0000000000c1","code":"1","type":"PRIMARY"}""",
                """
                {"uuid":"00000000-0000-4000-8000-0000000000c1","codeSystem":"CAS","type":"PRIMARY"}""",
                """
                {"codeSystem":"CAS","code":"1","type":"PRIMARY"}""",
                """
                {"uuid":"not a uuid","codeSystem":"CAS","code":"1","type":"PRIMARY"}""")) {
            assertThrows(ImportException.class, () -> Substance.of(record("""
                    {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","names":[],"codes":[%s]}
                    """.formatted(UUID_TEXT, bad))), bad);
        }
    }

    @Test
    void readsAChemicalsStructure() throws Exception {
        Substance substance = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical",
                 "structure":{"smiles":"[Na+]","formula":"Na","charge":1,"mwt":"22.98977","count":1.0,
                              "stereochemistry":"ACHIRAL","opticalActivity":"NONE","molfile":"left out"}}
                """.formatted(UUID_TEXT)));
        Substance.Structure structure = substance.structure().orElseThrow();
        assertEquals("[Na+]", structure.smiles());
        assertEquals("Na", structure.formula());
        assertEquals(1, structure.charge(), "the ion, not metallic sodium");
        assertEquals(new BigDecimal("22.98977"), structure.molecularWeight(), "exactly as GSRS gives it");
        assertEquals("ACHIRAL", structure.stereochemistry());
        assertEquals("NONE", structure.opticalActivity());
    }

    @Test
    void readsNoStructureWhenTheRecordHasNone() throws Exception {
        for (String structure : List.of("", ",\"structure\":null")) {
            Substance substance = Substance.of(record("""
                    {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"protein"%s}
                    """.formatted(UUID_TEXT, structure)));
            assertEquals(Optional.empty(), substance.structure(), structure);
        }
    }

    @Test
    void refusesAnIncompleteStructure() {
        String complete = "\"smiles\":\"C\",\"formula\":\"CH4\",\"charge\":0,\"mwt\":\"16.04\","
                + "\"stereochemistry\":\"ACHIRAL\",\"opticalActivity\":\"NONE\"";
        for (String structure : List.of(
                complete.replace("\"smiles\":\"C\",", ""),
                complete.replace("\"formula\":\"CH4\",", ""),
                complete.replace("\"charge\":0,", ""),
                complete.replace("\"charge\":0", "\"charge\":0.5"),
                complete.replace("\"mwt\":\"16.04\",", ""),
                complete.replace("16.04", "heavy"),
                complete.replace("\"stereochemistry\":\"ACHIRAL\",", ""),
                complete.replace(",\"opticalActivity\":\"NONE\"", ""))) {
            assertThrows(ImportException.class, () -> Substance.of(record("""
                    {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","structure":{%s}}
                    """.formatted(UUID_TEXT, structure))), structure);
        }
    }

    @Test
    void definesTheChemicalStructurePatternsConceptsUnderModelConcept() {
        UUID namespace = UUID.fromString(GsrsTerms.DEFAULT_NAMESPACE);
        List<Shared> structureConcepts = List.of(Shared.STRUCTURED_SUBSTANCE, Shared.STRUCTURAL_DEFINITION,
                Shared.SMILES, Shared.ATOM_CONNECTIVITY, Shared.MOLECULAR_FORMULA, Shared.ELEMENTAL_COMPOSITION,
                Shared.NET_CHARGE, Shared.IONIC_STATE, Shared.MOLECULAR_WEIGHT, Shared.MOLECULAR_MASS,
                Shared.STEREOCHEMISTRY, Shared.SPATIAL_ARRANGEMENT, Shared.OPTICAL_ACTIVITY, Shared.LIGHT_ROTATION);
        for (Shared shared : structureConcepts) {
            assertEquals(GsrsTerms.MODEL_CONCEPT.publicId(), shared.parent(namespace), shared.name());
        }
        Set<UUID> minted = new HashSet<>();
        for (Shared shared : Shared.values()) {
            assertTrue(minted.add(shared.uuid(namespace)), shared.name());
        }
        for (SharedPattern pattern : SharedPattern.values()) {
            assertTrue(minted.add(pattern.uuid(namespace)), pattern.name());
        }
        assertEquals(SharedPattern.CHEMICAL_STRUCTURE.uuid(namespace),
                UuidT5Generator.get(namespace, "shared|chemical structure"));
    }

    @Test
    void readsRelationshipsAsTheRecordStatesThem() throws Exception {
        String parent = "7a1e5c6e-1f0b-4c55-9d1e-3f7b2a9c0d11";
        Substance salt = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","relationships":[
                  {"uuid":"00000000-0000-4000-8000-0000000000a1","type":"PARENT->SALT/SOLVATE",
                   "relatedSubstance":{"refuuid":"%s","refPname":"EXAMPLE ACID"},"amount":{"uuid":"x"}},
                  {"uuid":"00000000-0000-4000-8000-0000000000a2","type":"ACTIVE MOIETY",
                   "relatedSubstance":{"refuuid":"%s"},"deprecated":true},
                  {"uuid":"00000000-0000-4000-8000-0000000000a3","type":"SUBSTANCE->SUB_ALTERNATE",
                   "relatedSubstance":{"refuuid":"%s"}}]}
                """.formatted(UUID_TEXT, parent, parent, parent)));
        assertEquals(3, salt.relationships().size());
        Substance.Relationship toParent = salt.relationships().get(0);
        assertEquals(UUID.fromString("00000000-0000-4000-8000-0000000000a1"), toParent.uuid());
        assertEquals("PARENT->SALT/SOLVATE", toParent.type(), "the parent's role first, this salt's second");
        assertEquals(UUID.fromString(parent), toParent.related());
        assertEquals(Optional.empty(), toParent.leftOut());
        assertEquals(Optional.of("deprecated"), salt.relationships().get(1).leftOut());
        assertEquals(Optional.of("to an alternative definition"), salt.relationships().get(2).leftOut());
    }

    @Test
    void readsNoRelationshipsWhenTheRecordHasNone() throws Exception {
        Substance substance = Substance.of(record("""
                {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"protein"}
                """.formatted(UUID_TEXT)));
        assertEquals(List.of(), substance.relationships());
    }

    @Test
    void refusesAnIncompleteRelationship() {
        String complete = "\"uuid\":\"00000000-0000-4000-8000-0000000000a1\",\"type\":\"ACTIVE MOIETY\","
                + "\"relatedSubstance\":{\"refuuid\":\"" + UUID_TEXT + "\"}";
        for (String relationship : List.of(
                complete.replace("\"uuid\":\"00000000-0000-4000-8000-0000000000a1\",", ""),
                complete.replace("\"type\":\"ACTIVE MOIETY\",", ""),
                complete.replace(",\"relatedSubstance\":{\"refuuid\":\"" + UUID_TEXT + "\"}", ""),
                complete.replace("\"refuuid\":\"" + UUID_TEXT + "\"", "\"refPname\":\"NO UUID\""),
                complete.replace(UUID_TEXT, "not-a-uuid"))) {
            assertThrows(ImportException.class, () -> Substance.of(record("""
                    {"uuid":"%s","definitionType":"PRIMARY","substanceClass":"chemical","relationships":[{%s}]}
                    """.formatted(UUID_TEXT, relationship))), relationship);
        }
    }

    @Test
    void mintsAConceptPerRelationshipTypeUnderSubstanceRelationshipType() {
        UUID namespace = UUID.fromString(GsrsTerms.DEFAULT_NAMESPACE);
        assertEquals(UuidT5Generator.get(namespace, "relationship type|ACTIVE MOIETY"),
                GsrsTerms.relationshipTypeUuid(namespace, "ACTIVE MOIETY"));
        assertFalse(GsrsTerms.relationshipTypeUuid(namespace, "PARENT->SALT/SOLVATE")
                .equals(GsrsTerms.relationshipTypeUuid(namespace, "SALT/SOLVATE->PARENT")), "each direction its own type");
        assertFalse(GsrsTerms.relationshipTypeUuid(namespace, "RXCUI").equals(GsrsTerms.codeSystemUuid(namespace, "RXCUI")));
        assertEquals(PublicIds.of(Shared.ROOT.uuid(namespace)),
                Shared.RELATIONSHIP_TYPE.parent(namespace));
        for (Shared shared : List.of(Shared.RELATING_SUBSTANCE, Shared.SUBSTANCE_CONNECTION, Shared.RELATIONSHIP_KIND,
                Shared.RELATED_SUBSTANCE, Shared.RELATIONSHIP_TARGET)) {
            assertEquals(GsrsTerms.MODEL_CONCEPT.publicId(), shared.parent(namespace), shared.name());
        }
        assertEquals(SharedPattern.SUBSTANCE_RELATIONSHIP.uuid(namespace),
                UuidT5Generator.get(namespace, "shared|substance relationship"));
    }

    @Test
    void mintsAnIdentifierSourcePerCodeSystem() {
        UUID namespace = UUID.fromString(GsrsTerms.DEFAULT_NAMESPACE);
        assertEquals(GsrsTerms.codeSystemUuid(namespace, "RXCUI"), GsrsTerms.codeSystemUuid(namespace, "RXCUI"));
        assertFalse(GsrsTerms.codeSystemUuid(namespace, "RXCUI").equals(GsrsTerms.codeSystemUuid(namespace, "CAS")));
        for (Shared shared : Shared.values()) {
            assertFalse(shared.uuid(namespace).equals(GsrsTerms.codeSystemUuid(namespace, "RXCUI")), shared.name());
        }
    }

    @Test
    void writesRxcuisUnderRxNormsRxcuiSource() {
        KnownSource rxcui = KnownSource.ofCodeSystem("RXCUI").orElseThrow();
        assertEquals(UUID.fromString("edcf08eb-f5c1-4893-9a51-53a9d8201d8f"), rxcui.uuid(),
                "the RxNorm importer's RXCUI_IDENTIFIER, from its starter data");
        assertEquals("RxNorm Concept Unique Identifier", rxcui.fullyQualifiedName());
        assertEquals(UUID.fromString("f67a5f86-6982-412e-b96c-2e99be52b7e2"), rxcui.fullyQualifiedNameUuid());
        assertEquals("RxCUI", rxcui.regularName());
        assertEquals(UUID.fromString("566db3fd-2b99-4a61-8753-aed4a06544c7"), rxcui.regularNameUuid());
        assertFalse(rxcui.uuid().equals(GsrsTerms.codeSystemUuid(UUID.fromString(GsrsTerms.DEFAULT_NAMESPACE), "RXCUI")),
                "not the source GSRS would mint");
    }

    @Test
    void mintsItsOwnSourceForEveryOtherCodeSystem() {
        for (String system : List.of("CAS", "NCI_THESAURUS", "rxcui", "RXCUI ")) {
            assertEquals(Optional.empty(), KnownSource.ofCodeSystem(system), system);
        }
    }

    @Test
    void stampsAtNoonUtcSoTheReleaseDateShowsEverywhere() {
        LocalDate release = LocalDate.of(2026, 8, 6);
        Instant stamp = Instant.ofEpochMilli(GsrsImporter.stampTime(release));
        assertEquals(Instant.parse("2026-08-06T12:00:00Z"), stamp);
        for (String zone : List.of("Pacific/Honolulu", "America/Los_Angeles", "America/New_York", "Europe/London",
                "Asia/Tokyo")) {
            assertEquals(release, stamp.atZone(ZoneId.of(zone)).toLocalDate(), zone);
        }
    }

    /** A code in the dump's shape, with the next made-up UUID. */
    private String code(String system, String code, String type, boolean deprecated) {
        return """
                {"uuid":"00000000-0000-4000-9000-%012d","codeSystem":"%s","code":"%s","type":"%s","deprecated":%s}"""
                .formatted(++nameCount, system, code, type, deprecated);
    }

    /** A name in the dump's shape, English, with the next made-up UUID: ...0001, ...0002, .... */
    private String name(String text, String type, boolean displayName) {
        return """
                {"uuid":"00000000-0000-4000-8000-%012d","name":"%s","type":"%s","languages":["en"],"displayName":%s}"""
                .formatted(++nameCount, text, type, displayName);
    }

    private static List<String> texts(List<Substance.Name> names) {
        return names.stream().map(Substance.Name::name).toList();
    }

    private static JsonNode record(String json) throws Exception {
        return MAPPER.readTree(json);
    }
}
