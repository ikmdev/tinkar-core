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
package dev.ikm.tinkar.integration.importer;

import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.util.uuid.UuidUtil;
import dev.ikm.tinkar.coordinate.Calculators;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.stamp.calculator.StampCalculator;
import dev.ikm.tinkar.entity.ConceptEntityVersion;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiom;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpression;
import dev.ikm.tinkar.fixtures.TestConstants;
import dev.ikm.tinkar.importer.ImportReport;
import dev.ikm.tinkar.importer.ImportSource;
import dev.ikm.tinkar.importer.KnowledgeImporters;
import dev.ikm.tinkar.importer.StoreWriter;
import dev.ikm.tinkar.integration.helper.DataStore;
import dev.ikm.tinkar.integration.helper.TestHelper;
import dev.ikm.tinkar.terms.EntityFacade;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The SNOMED CT RF2 importer over the IKE starter set, on a release small enough to read: a root,
 * two children stated by OWL axioms, one of them retired a year later, with descriptions, US
 * dialect acceptability, and a LOINC code as an alternate identifier. A third child is retired
 * with its axiom, as a release retires a concept: its stated definition stays active and becomes
 * primitive. An attribute retired with its property axioms becomes a primitive concept under its
 * parent attribute, and one that states no parent goes under Concept model object attribute. Effective times make it a full release with history. Then RxNorm OWL over it: a class with only a label, and a drug
 * that cross-references a SNOMED CT concept and is defined by both.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SnomedRf2ImporterIT {

    private static final String ROOT = "138875005";
    private static final String HEART = "80891009";
    private static final String OLD_HEART = "302509004";
    private static final String OLD_VALVE = "17401000";
    private static final String OLD_ATTRIBUTE = "363700003";
    private static final String OLD_PART = "123005000";
    private static final String OBJECT_ATTRIBUTE = "762705008";
    private static final String CORE = "900000000000207008";
    private static final String FSN = "900000000000003001";
    private static final String SYNONYM = "900000000000013009";
    private static final String NOT_CASE_SENSITIVE = "900000000000448009";
    private static final String US = "900000000000509007";
    private static final String PREFERRED = "900000000000548007";
    private static final String LOINC_CODE_SCHEME = "705114005";
    private static final String FINDING_SITE = "363698007";

    @TempDir
    Path temp;

    private Path release;
    private Path rxnormDir;

    @BeforeAll
    void startStore(@TempDir Path dir) throws IOException {
        TestHelper.startDataBase(DataStore.EPHEMERAL_STORE);
        TestHelper.loadDataFile(TestConstants.PB_STARTER_DATA_REASONED);
        release = writeRelease(dir.resolve("SnomedCT_InternationalRF2_PRODUCTION_20250101T120000Z"));
        rxnormDir = Files.createDirectories(dir.resolve("rxnorm"));
    }

    @AfterAll
    void stopStore() {
        TestHelper.stopDatabase();
    }

    @Test
    @Order(1)
    void importsTheRelease() {
        ImportReport report = importRelease();
        assertEquals("SnomedCT_InternationalRF2_PRODUCTION_20250101T120000Z", report.sourceVersion());
        assertTrue(report.written() > 0, report.toString());
        assertEquals(12L, report.details().get("OWL axioms"), report.toString());

        StampCalculator stamps = Calculators.Stamp.DevelopmentLatest();
        long heart = nid(HEART);
        assertTrue(EntityHandle.get(heart).entity().isPresent(), "the concept is written");
        Latest<ConceptEntityVersion> oldHeart = stamps.latest(nid(OLD_HEART));
        assertTrue(oldHeart.isPresent());
        assertFalse(oldHeart.get().active(), "a concept retired in the later release is inactive");
        assertEquals(2, EntityHandle.get(nid(OLD_HEART)).expectConcept().versions().size(),
                "a full release keeps both versions");

        SemanticEntityVersion description = only(heart, KernelPattern.DESCRIPTION_PATTERN.nid(), stamps);
        assertEquals("Heart structure (body structure)", description.fieldValues().get(1));
        assertEquals(KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE.nid(),
                ((EntityFacade) description.fieldValues().get(3)).nid(),
                "SNOMED's description type resolves to the kernel's");
        assertEquals(KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE.nid(), ((EntityFacade) description.fieldValues().get(2)).nid());

        SemanticEntityVersion dialect = only(description.nid(), KernelPattern.US_DIALECT_PATTERN.nid(), stamps);
        assertEquals(KernelConcept.PREFERRED.nid(), ((EntityFacade) dialect.fieldValues().get(0)).nid());

        List<Object> identifiers = EntityService.get().semanticsForComponentOfPattern(heart, KernelPattern.IDENTIFIER_PATTERN.nid())
                .map(s -> stamps.latest(s).get().fieldValues().get(1)).map(Object.class::cast).toList();
        assertTrue(identifiers.contains(HEART), "the SCTID is an identifier: " + identifiers);
        assertTrue(identifiers.contains("8867-4"), "the LOINC code is an identifier: " + identifiers);

        assertTrue(EntityService.get().semanticsForComponentOfPattern(heart, KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN.nid())
                .findAny().isPresent(), "the OWL axiom becomes an EL++ stated axiom");
    }

    /**
     * A release retires a concept's axiom with the concept. The stated definition is not retired:
     * its version at that time is active and primitive, one necessary set of what the retired
     * axiom stated. An axiom the release retired earlier, because another replaced it, is no part
     * of it.
     */
    @Test
    @Order(2)
    void retiredAxiomLeavesAnActivePrimitiveStatedDefinition() {
        StampCalculator stamps = Calculators.Stamp.DevelopmentLatest();
        long valve = nid(OLD_VALVE);
        Latest<ConceptEntityVersion> concept = stamps.latest(valve);
        assertTrue(concept.isPresent() && !concept.get().active(), "the concept is retired");

        SemanticEntity<SemanticEntityVersion> definition = statedDefinition(valve);
        assertEquals(3, definition.versions().size(), "one version for each time the axioms changed");
        for (SemanticEntityVersion version : definition.versions()) {
            assertTrue(version.active(), "no version of the stated definition is retired: the one at " + version.stamp().time());
        }

        LogicalExpression replaced = versionAt(definition, "2024-07-01").fieldAsLogicalExpression(0);
        assertEquals(1, replaced.nodesOfType(LogicalAxiom.LogicalSet.SufficientSet.class).size(),
                "while its axiom is active the concept is defined as the axiom states");

        SemanticEntityVersion latest = stamps.latest(definition).get();
        assertEquals(time("2025-01-01"), latest.stamp().time(), "the latest version is at the time of the retirement");
        LogicalExpression primitive = latest.fieldAsLogicalExpression(0);
        assertEquals(0, primitive.nodesOfType(LogicalAxiom.LogicalSet.SufficientSet.class).size(), "no sufficient set");
        assertEquals(0, primitive.nodesOfType(LogicalAxiom.LogicalSet.InclusionSet.class).size(), "no inclusion set");
        assertEquals(1, primitive.nodesOfType(LogicalAxiom.LogicalSet.NecessarySet.class).size(), "one necessary set");
        List<Long> named = primitive.nodesOfType(LogicalAxiom.Atom.ConceptAxiom.class).stream()
                .map(axiom -> axiom.concept().nid()).toList();
        assertTrue(named.contains(nid(ROOT)), "the parent the retired axiom stated is kept");
        assertTrue(named.contains(nid(HEART)), "the role the retired axiom stated is kept");
        assertFalse(named.contains(nid(OLD_HEART)), "the parent of an axiom replaced earlier is not brought back");
    }

    /**
     * A release states an attribute with property axioms and retires them with the attribute. The
     * retired attribute is a primitive concept under its parent attribute and no longer a role: its
     * stated definition has one necessary set and no property set, without the transitive marker.
     */
    @Test
    @Order(3)
    void retiredAttributeIsAPrimitiveConceptUnderItsParentAttribute() {
        StampCalculator stamps = Calculators.Stamp.DevelopmentLatest();
        SemanticEntity<SemanticEntityVersion> definition = statedDefinition(nid(OLD_ATTRIBUTE));
        assertEquals(2, definition.versions().size(), "one version for each time the axioms changed");

        LogicalExpression role = versionAt(definition, "2024-01-01").fieldAsLogicalExpression(0);
        assertEquals(1, role.nodesOfType(LogicalAxiom.LogicalSet.PropertySet.class).size(),
                "while its axioms are active the attribute is a role");

        SemanticEntityVersion latest = stamps.latest(definition).get();
        assertTrue(latest.active(), "the stated definition of a retired attribute is active");
        assertEquals(time("2025-01-01"), latest.stamp().time(), "the latest version is at the time of the retirement");
        LogicalExpression primitive = latest.fieldAsLogicalExpression(0);
        assertEquals(0, primitive.nodesOfType(LogicalAxiom.LogicalSet.PropertySet.class).size(), "no property set");
        assertEquals(1, primitive.nodesOfType(LogicalAxiom.LogicalSet.NecessarySet.class).size(), "one necessary set");
        List<Long> named = primitive.nodesOfType(LogicalAxiom.Atom.ConceptAxiom.class).stream()
                .map(axiom -> axiom.concept().nid()).toList();
        assertEquals(List.of(nid(FINDING_SITE)), named, "its parent attribute, and not the transitive marker");
    }

    /**
     * An attribute stated only as transitive names no parent, as Part of did. Retired, it is a
     * primitive concept under Concept model object attribute, the root of SNOMED CT's object
     * attributes, which the importer names for it.
     */
    @Test
    @Order(3)
    void retiredAttributeThatStatesNoParentGoesUnderTheObjectAttributeRoot() {
        SemanticEntity<SemanticEntityVersion> definition = statedDefinition(nid(OLD_PART));
        assertEquals(2, definition.versions().size(), "one version for each time the axiom changed");
        LogicalExpression role = versionAt(definition, "2024-01-01").fieldAsLogicalExpression(0);
        assertEquals(1, role.nodesOfType(LogicalAxiom.LogicalSet.PropertySet.class).size(),
                "while its axiom is active the attribute is a role");

        SemanticEntityVersion latest = Calculators.Stamp.DevelopmentLatest().latest(definition).get();
        assertTrue(latest.active(), "the stated definition of a retired attribute is active");
        LogicalExpression primitive = latest.fieldAsLogicalExpression(0);
        assertEquals(0, primitive.nodesOfType(LogicalAxiom.LogicalSet.PropertySet.class).size(), "no property set");
        assertEquals(1, primitive.nodesOfType(LogicalAxiom.LogicalSet.NecessarySet.class).size(), "one necessary set");
        List<Long> named = primitive.nodesOfType(LogicalAxiom.Atom.ConceptAxiom.class).stream()
                .map(axiom -> axiom.concept().nid()).toList();
        assertEquals(List.of(nid(OBJECT_ATTRIBUTE)), named, "the root of the object attributes, and not the transitive marker");
    }

    /** A concept retired while its axiom stays active, as a release can leave it: defined as stated. */
    @Test
    @Order(4)
    void retiredConceptWithAnActiveAxiomIsDefinedAsStated() {
        SemanticEntity<SemanticEntityVersion> definition = statedDefinition(nid(OLD_HEART));
        assertEquals(1, definition.versions().size(), "the axiom did not change, so the definition has one version");
        assertTrue(definition.versions().getFirst().active());
    }

    @Test
    @Order(5)
    void konceptsNameParentsNotRoleFillers() {
        long heart = nid(HEART);
        String yaml = dev.ikm.tinkar.entity.builder.KonceptExtractor.extractYaml(null, candidate -> candidate == heart);
        String broader = yaml.lines().filter(line -> line.strip().startsWith("broader:")).findFirst().orElseThrow();
        // The SNOMED CT root is the kernel's Health concept, which carries its UUID.
        assertEquals("broader: [HealthConcept]", broader.strip(),
                "only the stated parent, not the finding site's filler, is broader");
        String axiom = yaml.lines().filter(line -> line.strip().startsWith("axiom:")).findFirst().orElseThrow();
        assertTrue(axiom.contains("∃"), "the role is rendered as a restriction: " + axiom);
    }

    @Test
    @Order(6)
    void replayingWritesNothing() {
        ImportReport again = importRelease();
        assertEquals(0, again.written(), again.toString());
        assertEquals(0, again.versioned(), again.toString());
        assertTrue(again.unchanged() > 0, again.toString());
        assertEquals(3, statedDefinition(nid(OLD_VALVE)).versions().size(),
                "the stated definition of a retired concept gets no version from a replay");
        assertEquals(2, statedDefinition(nid(OLD_ATTRIBUTE)).versions().size(),
                "nor does the stated definition of a retired attribute");
        assertEquals(2, statedDefinition(nid(OLD_PART)).versions().size(),
                "nor that of a retired attribute that states no parent");
    }

    @Test
    @Order(7)
    void importsRxnormOverSnomed() throws IOException {
        Path owl = rxnormDir.resolve("Pilot-Defined-RxNorm-with-SNCT-classes-2024-04-10-test.owl");
        Files.writeString(owl, String.join("\n",
                "Prefix(:=<http://mor.nlm.nih.gov/RXNORM/>)",
                "Ontology(<http://mor.nlm.nih.gov/RXNORM/test>",
                "# Class: <http://mor.nlm.nih.gov/RXNORM/999> (Drug)",
                "AnnotationAssertion(rdfs:label <http://mor.nlm.nih.gov/RXNORM/999> \"RxNorm drug\")",
                "SubClassOf(<http://mor.nlm.nih.gov/RXNORM/999> <http://snomed.info/id/" + ROOT + ">)",
                "",
                "# Class: <http://mor.nlm.nih.gov/RXNORM/1191> (Aspirin)",
                "AnnotationAssertion(:RxNorm_Name <http://mor.nlm.nih.gov/RXNORM/1191> \"aspirin\")",
                "AnnotationAssertion(oboInOwl:hasDbXref <http://mor.nlm.nih.gov/RXNORM/1191> \"RxCUI: 1191\")",
                "AnnotationAssertion(oboInOwl:hasDbXref <http://mor.nlm.nih.gov/RXNORM/1191> \"SNOMEDCT: " + OLD_HEART + "\")",
                "EquivalentClasses(<http://mor.nlm.nih.gov/RXNORM/1191> ObjectIntersectionOf(<http://mor.nlm.nih.gov/RXNORM/999> <http://snomed.info/id/" + HEART + ">))",
                ")", ""));
        ImportReport report = inLoadPhase("rxnorm-owl", owl);
        assertEquals(2L, report.details().get("classes"), report.toString());
        assertEquals(2L, report.details().get("axioms"), report.toString());

        long aspirin = nid(OLD_HEART);
        assertTrue(PrimitiveData.publicId(aspirin).asUuidList().size() >= 2,
                "the RxNorm concept is merged with the SNOMED CT concept it cross-references");
        StampCalculator stamps = Calculators.Stamp.DevelopmentLatest();
        List<Object> identifiers = EntityService.get().semanticsForComponentOfPattern(aspirin, KernelPattern.IDENTIFIER_PATTERN.nid())
                .map(s -> stamps.latest(s).get().fieldValues().get(1)).map(Object.class::cast).toList();
        assertTrue(identifiers.contains("1191"), "the RxCUI is an identifier: " + identifiers);
        assertTrue(EntityService.get().semanticsForComponentOfPattern(aspirin, KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN.nid())
                .findAny().isPresent(), "the RxNorm axiom becomes an EL++ stated axiom");

        // RxNorm's transform writes RxNorm's version of the merged concept's definition, at RxNorm's
        // time, and leaves SNOMED CT's history to SNOMED CT: a path holds one version per time.
        SemanticEntity<SemanticEntityVersion> definition = EntityService.get()
                .semanticsForComponentOfPattern(aspirin, KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN.nid())
                .findFirst().orElseThrow();
        Map<String, List<String>> versionsByTimeOnPath = new java.util.TreeMap<>();
        for (SemanticEntityVersion version : definition.versions()) {
            versionsByTimeOnPath.computeIfAbsent(version.stamp().time() + " on " + version.stamp().pathNid(),
                    key -> new java.util.ArrayList<>()).add(PrimitiveData.text(version.stamp().moduleNid()));
        }
        versionsByTimeOnPath.forEach((timeOnPath, modules) ->
                assertEquals(1, modules.size(), "versions at " + timeOnPath + ": " + modules));
        long rxnormTime = java.time.LocalDate.parse("2024-04-10").atStartOfDay(java.time.ZoneOffset.UTC)
                .toInstant().toEpochMilli();
        List<Long> rxnormVersionTimes = definition.versions().stream()
                .filter(version -> "RxNorm Author".equals(PrimitiveData.text(version.stamp().authorNid())))
                .map(version -> version.stamp().time()).toList();
        assertEquals(List.of(rxnormTime), rxnormVersionTimes, "RxNorm adds one version, at its own release time");

        List<SemanticEntityVersion> names = EntityService.get()
                .semanticsForComponentOfPattern(aspirin, KernelPattern.DESCRIPTION_PATTERN.nid())
                .map(s -> stamps.latest(s).get()).toList();
        SemanticEntityVersion rxnormName = names.stream().filter(d -> "aspirin".equals(d.fieldValues().get(1))).findFirst().orElseThrow();
        assertEquals(KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE.nid(), ((EntityFacade) rxnormName.fieldValues().get(3)).nid(),
                "on a concept merged with SNOMED CT, RxNorm's name is a regular name, SNOMED CT's FSN the only one");

        long drug = PrimitiveData.nid(PublicIds.of(dev.ikm.tinkar.common.util.uuid.UuidT5Generator.get(
                UuidUtil.SNOMED_NAMESPACE, "999rxnorm")));
        List<Object> drugIdentifiers = EntityService.get().semanticsForComponentOfPattern(drug, KernelPattern.IDENTIFIER_PATTERN.nid())
                .map(s -> stamps.latest(s).get().fieldValues().get(1)).map(Object.class::cast).toList();
        assertTrue(drugIdentifiers.contains("999"), "a class with only a label carries its IRI's RxCUI: " + drugIdentifiers);

        // IKM authored its RxNorm starter data by hand, one commit for each edit, so each of its stated
        // definitions' edits was a moment of its own for the reasoner. The importer writes the latest
        // state of each component as one layer: the RxNorm starter data author, the Primordial module,
        // the Primordial (pre-inception) time, the release's path.
        java.util.Set<Long> starterStampNids = new java.util.HashSet<>();
        for (String component : List.of("eaeb4482-4c5b-4c0c-9d41-fa021bd10c30", "2449b622-3e00-4cc8-b386-ed87ead8286b",
                "d2a8460f-0676-4f0b-aa0f-b6275b5506a0", "8b5f06c8-4ec5-4918-8a6c-fa11fe41264a")) {
            long componentNid = PrimitiveData.nid(PublicIds.of(UUID.fromString(component)));
            EntityHandle.get(componentNid).expectEntity().versions()
                    .forEach(version -> starterStampNids.add(version.stampNid()));
            EntityService.get().forEachSemanticForComponent(componentNid, semantic -> {
                if (semantic.patternNid() != KernelPattern.EL_PLUS_PLUS_INFERRED_AXIOMS_PATTERN.nid()
                        && semantic.patternNid() != KernelPattern.INFERRED_NAVIGATION_PATTERN.nid()
                        && semantic.patternNid() != KernelPattern.STATED_NAVIGATION_PATTERN.nid()) {
                    semantic.versions().forEach(version -> starterStampNids.add(version.stampNid()));
                }
            });
        }
        assertEquals(1, starterStampNids.size(), "one stamp for the starter data: " + starterStampNids.stream()
                .map(stampNid -> EntityHandle.get(stampNid).expectStamp().toString()).toList());
        dev.ikm.tinkar.entity.StampEntity starterStamp = EntityHandle.get(starterStampNids.iterator().next()).expectStamp();
        assertEquals(PrimitiveData.PRE_INCEPTION_TIME, starterStamp.time());
        assertEquals(KernelConcept.PRIMORDIAL_MODULE.nid(), starterStamp.moduleNid());
        assertEquals("RxNorm Starter Data Author", PrimitiveData.text(starterStamp.authorNid()));
    }

    /**
     * An extension over the edition, as the LOINC collaboration and NUVA are imported: its own
     * author and module, and an OWL axiom on a concept of the edition, at its own effective time.
     * Its transform writes the extension's version of that concept's definition and leaves the
     * edition's history to the edition: a path holds one version per time.
     */
    @Test
    @Order(8)
    void importsAnExtensionOverTheEdition(@TempDir Path dir) throws IOException {
        String extensionModule = "11010000107";
        Path extension = dir.resolve("SnomedCT_TestExtension_PRODUCTION_XX1010000_20250301T120000Z");
        Path terminology = Files.createDirectories(extension.resolve("Full/Terminology"));
        write(terminology.resolve("sct2_Concept_Full_XX1010000_20250301.txt"),
                "id\teffectiveTime\tactive\tmoduleId\tdefinitionStatusId");
        write(terminology.resolve("sct2_sRefset_OWLExpressionFull_XX1010000_20250301.txt"),
                "id\teffectiveTime\tactive\tmoduleId\trefsetId\treferencedComponentId\towlExpression",
                "00000000-0000-4000-8000-000000000005\t20250301\t1\t" + extensionModule + "\t733073007\t" + HEART
                        + "\tSubClassOf(:" + HEART + " :" + FINDING_SITE + ")");
        ImportReport report = inLoadPhase("snomed-rf2", extension, Map.of("author", "Test Extension Author"));
        assertEquals(1L, report.details().get("OWL axioms"), report.toString());

        SemanticEntity<SemanticEntityVersion> definition = EntityService.get()
                .semanticsForComponentOfPattern(nid(HEART), KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN.nid())
                .findFirst().orElseThrow();
        Map<String, List<String>> versionsByTimeOnPath = new java.util.TreeMap<>();
        for (SemanticEntityVersion version : definition.versions()) {
            versionsByTimeOnPath.computeIfAbsent(version.stamp().time() + " on " + version.stamp().pathNid(),
                    key -> new java.util.ArrayList<>()).add(PrimitiveData.text(version.stamp().authorNid()));
        }
        versionsByTimeOnPath.forEach((timeOnPath, authors) ->
                assertEquals(1, authors.size(), "versions at " + timeOnPath + ": " + authors));
        long extensionTime = java.time.LocalDate.parse("2025-03-01").atStartOfDay(java.time.ZoneOffset.UTC)
                .toInstant().toEpochMilli();
        List<Long> extensionVersionTimes = definition.versions().stream()
                .filter(version -> "Test Extension Author".equals(PrimitiveData.text(version.stamp().authorNid())))
                .map(version -> version.stamp().time()).toList();
        assertEquals(List.of(extensionTime), extensionVersionTimes, "the extension adds one version, at its own time");
    }

    private ImportReport importRelease() {
        return inLoadPhase("snomed-rf2", release);
    }

    private static ImportReport inLoadPhase(String importer, Path source) {
        return inLoadPhase(importer, source, Map.of());
    }

    /** An import as kb-assemble runs one: inside the bulk-load bracket. */
    private static ImportReport inLoadPhase(String importer, Path source, Map<String, String> options) {
        EntityService.get().beginLoadPhase();
        try {
            return KnowledgeImporters.named(importer).importInto(new ImportSource(source, options),
                    new StoreWriter(Calculators.Stamp.DevelopmentLatest()));
        } finally {
            EntityService.get().endLoadPhase();
        }
    }

    private static long nid(String sctid) {
        return PrimitiveData.nid(PublicIds.of(UuidUtil.fromSNOMED(sctid)));
    }

    private static SemanticEntityVersion only(long componentNid, long patternNid, StampCalculator stamps) {
        List<SemanticEntity<SemanticEntityVersion>> semantics =
                EntityService.get().semanticsForComponentOfPattern(componentNid, patternNid).toList();
        assertEquals(1, semantics.size(), "one semantic of the pattern on the component");
        return stamps.latest(semantics.getFirst()).get();
    }

    private static SemanticEntity<SemanticEntityVersion> statedDefinition(long conceptNid) {
        List<SemanticEntity<SemanticEntityVersion>> definitions = EntityService.get()
                .semanticsForComponentOfPattern(conceptNid, KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN.nid()).toList();
        assertEquals(1, definitions.size(), "a concept has one stated definition");
        return definitions.getFirst();
    }

    private static SemanticEntityVersion versionAt(SemanticEntity<SemanticEntityVersion> semantic, String date) {
        long time = time(date);
        return semantic.versions().stream().filter(version -> version.stamp().time() == time).findFirst().orElseThrow();
    }

    private static long time(String date) {
        return java.time.LocalDate.parse(date).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
    }

    private static Path writeRelease(Path root) throws IOException {
        Path terminology = Files.createDirectories(root.resolve("Full/Terminology"));
        Path language = Files.createDirectories(root.resolve("Full/Refset/Language"));
        write(terminology.resolve("sct2_Concept_Full_INT_20250101.txt"),
                "id\teffectiveTime\tactive\tmoduleId\tdefinitionStatusId",
                ROOT + "\t20240101\t1\t" + CORE + "\t900000000000074008",
                HEART + "\t20240101\t1\t" + CORE + "\t900000000000074008",
                FINDING_SITE + "\t20240101\t1\t" + CORE + "\t900000000000074008",
                OLD_HEART + "\t20240101\t1\t" + CORE + "\t900000000000074008",
                OLD_HEART + "\t20250101\t0\t" + CORE + "\t900000000000074008",
                OLD_VALVE + "\t20240101\t1\t" + CORE + "\t900000000000074008",
                OLD_VALVE + "\t20240701\t1\t" + CORE + "\t900000000000073002",
                OLD_VALVE + "\t20250101\t0\t" + CORE + "\t900000000000073002",
                OLD_ATTRIBUTE + "\t20240101\t1\t" + CORE + "\t900000000000074008",
                OLD_ATTRIBUTE + "\t20250101\t0\t" + CORE + "\t900000000000074008",
                OBJECT_ATTRIBUTE + "\t20240101\t1\t" + CORE + "\t900000000000074008",
                OLD_PART + "\t20240101\t1\t" + CORE + "\t900000000000074008",
                OLD_PART + "\t20250101\t0\t" + CORE + "\t900000000000074008");
        write(terminology.resolve("sct2_Description_Full-en_INT_20250101.txt"),
                "id\teffectiveTime\tactive\tmoduleId\tconceptId\tlanguageCode\ttypeId\tterm\tcaseSignificanceId",
                "100001011\t20240101\t1\t" + CORE + "\t" + ROOT + "\ten\t" + FSN + "\tSNOMED CT Concept (SNOMED RT+CTV3)\t" + NOT_CASE_SENSITIVE,
                "100002011\t20240101\t1\t" + CORE + "\t" + HEART + "\ten\t" + FSN + "\tHeart structure (body structure)\t" + NOT_CASE_SENSITIVE,
                "100003011\t20240101\t1\t" + CORE + "\t" + OLD_HEART + "\ten\t" + SYNONYM + "\tCardiac structure\t" + NOT_CASE_SENSITIVE,
                "100004011\t20240101\t1\t" + CORE + "\t" + OLD_VALVE + "\ten\t" + FSN + "\tOld heart valve structure (body structure)\t" + NOT_CASE_SENSITIVE,
                "100005011\t20240101\t1\t" + CORE + "\t" + OLD_ATTRIBUTE + "\ten\t" + FSN + "\tOld site (attribute)\t" + NOT_CASE_SENSITIVE,
                "100006011\t20240101\t1\t" + CORE + "\t" + OBJECT_ATTRIBUTE + "\ten\t" + FSN + "\tConcept model object attribute (attribute)\t" + NOT_CASE_SENSITIVE,
                "100007011\t20240101\t1\t" + CORE + "\t" + OLD_PART + "\ten\t" + FSN + "\tPart of (attribute)\t" + NOT_CASE_SENSITIVE);
        UUID dialectRow = UUID.fromString("00000000-0000-4000-8000-000000000001");
        write(language.resolve("der2_cRefset_LanguageFull-en_INT_20250101.txt"),
                "id\teffectiveTime\tactive\tmoduleId\trefsetId\treferencedComponentId\tacceptabilityId",
                dialectRow + "\t20240101\t1\t" + CORE + "\t" + US + "\t100002011\t" + PREFERRED);
        write(terminology.resolve("sct2_Identifier_Full_INT_20250101.txt"),
                "alternateIdentifier\teffectiveTime\tactive\tmoduleId\tidentifierSchemeId\treferencedComponentId",
                "8867-4\t20240101\t1\t" + CORE + "\t" + LOINC_CODE_SCHEME + "\t" + HEART);
        write(terminology.resolve("sct2_sRefset_OWLExpressionFull_INT_20250101.txt"),
                "id\teffectiveTime\tactive\tmoduleId\trefsetId\treferencedComponentId\towlExpression",
                "00000000-0000-4000-8000-000000000002\t20240101\t1\t" + CORE + "\t733073007\t" + HEART
                        + "\tSubClassOf(:" + HEART + " ObjectIntersectionOf(:" + ROOT + " ObjectSomeValuesFrom(:609096000"
                        + " ObjectSomeValuesFrom(:" + FINDING_SITE + " :" + OLD_HEART + "))))",
                "00000000-0000-4000-8000-000000000003\t20240101\t1\t" + CORE + "\t733073007\t" + OLD_HEART
                        + "\tSubClassOf(:" + OLD_HEART + " :" + ROOT + ")",
                // An axiom replaced by another, then that one retired with the concept.
                "00000000-0000-4000-8000-000000000006\t20240101\t1\t" + CORE + "\t733073007\t" + OLD_VALVE
                        + "\tSubClassOf(:" + OLD_VALVE + " :" + OLD_HEART + ")",
                "00000000-0000-4000-8000-000000000006\t20240701\t0\t" + CORE + "\t733073007\t" + OLD_VALVE
                        + "\tSubClassOf(:" + OLD_VALVE + " :" + OLD_HEART + ")",
                "00000000-0000-4000-8000-000000000007\t20240701\t1\t" + CORE + "\t733073007\t" + OLD_VALVE
                        + "\tEquivalentClasses(:" + OLD_VALVE + " ObjectIntersectionOf(:" + ROOT + " ObjectSomeValuesFrom(:609096000"
                        + " ObjectSomeValuesFrom(:" + FINDING_SITE + " :" + HEART + "))))",
                "00000000-0000-4000-8000-000000000007\t20250101\t0\t" + CORE + "\t733073007\t" + OLD_VALVE
                        + "\tEquivalentClasses(:" + OLD_VALVE + " ObjectIntersectionOf(:" + ROOT + " ObjectSomeValuesFrom(:609096000"
                        + " ObjectSomeValuesFrom(:" + FINDING_SITE + " :" + HEART + "))))",
                // An attribute, stated by property axioms and retired with them.
                "00000000-0000-4000-8000-000000000008\t20240101\t1\t" + CORE + "\t733073007\t" + OLD_ATTRIBUTE
                        + "\tSubObjectPropertyOf(:" + OLD_ATTRIBUTE + " :" + FINDING_SITE + ")",
                "00000000-0000-4000-8000-000000000008\t20250101\t0\t" + CORE + "\t733073007\t" + OLD_ATTRIBUTE
                        + "\tSubObjectPropertyOf(:" + OLD_ATTRIBUTE + " :" + FINDING_SITE + ")",
                "00000000-0000-4000-8000-000000000009\t20240101\t1\t" + CORE + "\t733073007\t" + OLD_ATTRIBUTE
                        + "\tTransitiveObjectProperty(:" + OLD_ATTRIBUTE + ")",
                "00000000-0000-4000-8000-000000000009\t20250101\t0\t" + CORE + "\t733073007\t" + OLD_ATTRIBUTE
                        + "\tTransitiveObjectProperty(:" + OLD_ATTRIBUTE + ")",
                // An attribute stated only as transitive, retired with that axiom.
                "00000000-0000-4000-8000-00000000000a\t20240101\t1\t" + CORE + "\t733073007\t" + OLD_PART
                        + "\tTransitiveObjectProperty(:" + OLD_PART + ")",
                "00000000-0000-4000-8000-00000000000a\t20250101\t0\t" + CORE + "\t733073007\t" + OLD_PART
                        + "\tTransitiveObjectProperty(:" + OLD_PART + ")",
                "00000000-0000-4000-8000-000000000004\t20240101\t1\t" + CORE + "\t762103008\t734147008"
                        + "\tOntology(<http://snomed.info/sct/900000000000207008>)");
        return root;
    }

    private static void write(Path file, String... lines) throws IOException {
        Files.writeString(file, String.join("\r\n", lines) + "\r\n");
    }
}
