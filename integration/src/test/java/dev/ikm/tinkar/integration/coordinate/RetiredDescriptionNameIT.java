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

import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.util.uuid.UuidUtil;
import dev.ikm.tinkar.coordinate.Calculators;
import dev.ikm.tinkar.coordinate.Coordinates;
import dev.ikm.tinkar.coordinate.language.LanguageCoordinateRecord;
import dev.ikm.tinkar.coordinate.language.calculator.LanguageCalculator;
import dev.ikm.tinkar.coordinate.language.calculator.LanguageCalculatorWithCache;
import dev.ikm.tinkar.coordinate.stamp.StampCoordinateRecord;
import dev.ikm.tinkar.coordinate.stamp.StateSet;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.stamp.calculator.StampCalculator;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.fixtures.TestConstants;
import dev.ikm.tinkar.importer.ImportSource;
import dev.ikm.tinkar.importer.KnowledgeImporters;
import dev.ikm.tinkar.importer.StoreWriter;
import dev.ikm.tinkar.integration.helper.DataStore;
import dev.ikm.tinkar.integration.helper.TestHelper;
import dev.ikm.tinkar.terms.EntityFacade;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import org.eclipse.collections.api.factory.Lists;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The name a language calculator gives a concept that was renamed, under a stamp coordinate that
 * allows retired versions, as Komet's default view does.
 *
 * <p>SNOMED CT renames a concept by retiring the old description and adding a new one. The old
 * description's members of the language reference sets are retired with it, and a retired member
 * keeps the acceptability it had: the row still reads Preferred. The fixture is a small release
 * with that history, imported over the IKE starter set in an ephemeral store:
 * <ul>
 * <li>a concept whose preferred name "Number" was retired, and whose preferred name is now "Count";</li>
 * <li>a concept whose British spelling was once preferred in US English too, until a US spelling
 * was added and the British one's US member was retired;</li>
 * <li>a concept whose fully qualified name was retired for another;</li>
 * <li>a retired concept whose names are all retired;</li>
 * <li>a concept, with a history made for the test, whose only regular name is retired and whose fully
 * qualified name is active.</li>
 * </ul>
 *
 * <p>The calculator gave the retired "Number", in the SOLOR knowledge base for 21,638 active
 * SNOMED CT concepts: it took the retired member as a preference, so the retired and the active
 * description both read as preferred, and {@link Latest#sortByState()}, which is there to put the
 * active one first, compared the wrong version and never did.
 *
 * <p>The rule the tests state: an active description is given ahead of a retired one, also across
 * description types, so a concept whose regular name is retired is named by its active fully qualified
 * name. A retired description is given only when the component has no active one.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RetiredDescriptionNameIT {

    private static final String COUNT = "410681005";
    private static final String COUNSELING_NOT_WANTED = "170978003";
    private static final String ASPIRIN_PRODUCT = "7947003";
    private static final String RETIRED_CONCEPT = "302509004";
    private static final String NO_ACTIVE_REGULAR_NAME = "39607008";
    private static final String CORE = "900000000000207008";
    private static final String PRIMITIVE = "900000000000074008";
    private static final String FSN = "900000000000003001";
    private static final String SYNONYM = "900000000000013009";
    private static final String NOT_CASE_SENSITIVE = "900000000000448009";
    private static final String US = "900000000000509007";
    private static final String GB = "900000000000508004";
    private static final String PREFERRED = "900000000000548007";
    private static final String ACCEPTABLE = "900000000000549004";

    private int memberCount;

    @BeforeAll
    void startStoreAndImport(@TempDir Path dir) throws IOException {
        TestHelper.startDataBase(DataStore.EPHEMERAL_STORE);
        TestHelper.loadDataFile(TestConstants.PB_STARTER_DATA_REASONED);
        Path release = writeRelease(dir.resolve("SnomedCT_InternationalRF2_PRODUCTION_20250801T120000Z"));
        EntityService.get().beginLoadPhase();
        try {
            KnowledgeImporters.named("snomed-rf2").importInto(new ImportSource(release, Map.of()),
                    new StoreWriter(Calculators.Stamp.DevelopmentLatest()));
        } finally {
            EntityService.get().endLoadPhase();
        }
    }

    @AfterAll
    void stopStore() {
        TestHelper.stopDatabase();
    }

    /** The fixture is as a release leaves it: the retired name, and its retired member that still reads Preferred. */
    @Test
    void theRetiredNameKeepsARetiredMemberThatReadsPreferred() {
        StampCalculator stamps = Calculators.Stamp.DevelopmentLatest();
        SemanticEntityVersion number = description(COUNT, "Number");
        assertFalse(number.active(), "the old name is retired");
        SemanticEntityVersion member = stamps.latest(EntityService.get()
                .semanticsForComponentOfPattern(number.nid(), KernelPattern.US_DIALECT_PATTERN.nid()).findFirst().orElseThrow()).get();
        assertFalse(member.active(), "its US English member is retired with it");
        assertEquals(KernelConcept.PREFERRED.nid(), ((EntityFacade) member.fieldValues().get(0)).nid(),
                "a retired member keeps the acceptability it had");
        assertTrue(description(COUNT, "Count").active(), "the new name is active");
    }

    @Test
    void anActivePreferredNameIsGivenAheadOfARetiredOne() {
        LanguageCalculatorWithCache names = usEnglishAllowingRetired();
        assertEquals(Optional.of("Count"), names.getDescriptionText(nid(COUNT)));
        assertEquals(Optional.of("Count"), names.getRegularDescriptionText(nid(COUNT)));
        assertEquals(Optional.of("Count"), Calculators.View.Default().getDescriptionText(nid(COUNT)),
                "the default view allows retired versions, and names the concept as it is named now");
        assertEquals(usEnglishActiveOnly().getDescriptionText(nid(COUNT)), names.getDescriptionText(nid(COUNT)),
                "allowing retired versions does not change the name of an active concept");
        assertTrue(names.getDescription(nid(COUNT)).get().active(), "the description given is the active one");
    }

    /**
     * Komet's default view allows active and retired versions at the latest time. Under it each renamed
     * concept has the name it has under a view of active versions only, by every way of asking: the text,
     * the regular name, and the description itself.
     */
    @Test
    void theDefaultViewNamesARenamedConceptByItsActivePreferredName() {
        StampCoordinateRecord defaultStamp = Coordinates.View.DefaultView().stampCoordinate();
        assertEquals(StateSet.ACTIVE_AND_INACTIVE, defaultStamp.allowedStates(), "the default view allows retired versions");
        assertEquals(Long.MAX_VALUE, defaultStamp.stampPosition().time(), "the default view reads the latest versions");
        Map<String, String> preferredNames = Map.of(
                COUNT, "Count",
                ASPIRIN_PRODUCT, "Aspirin-containing product",
                COUNSELING_NOT_WANTED, "Counseling not wanted");
        preferredNames.forEach((sctid, name) -> {
            assertNamed(usEnglishActiveOnly(), sctid, name, "a view of active versions only");
            assertNamed(Calculators.View.Default(), sctid, name, "Komet's default view");
            assertNamed(usEnglishAllowingRetired(), sctid, name, "US English, retired versions allowed");
        });
        assertFalse(description(COUNT, "Number").active(), "\"Number\" is still there, retired");
    }

    /**
     * A retired regular name is not given ahead of an active fully qualified name: the concept is named by
     * the active description, as it is under a view of active versions only.
     */
    @Test
    void anActiveFullyQualifiedNameIsGivenAheadOfARetiredRegularName() {
        long concept = nid(NO_ACTIVE_REGULAR_NAME);
        assertFalse(description(NO_ACTIVE_REGULAR_NAME, "Lung part").active(), "the only regular name is retired");
        for (LanguageCalculator names : List.of(usEnglishActiveOnly(), Calculators.View.Default(), usEnglishAllowingRetired())) {
            assertEquals(Optional.of("Lung structure (body structure)"), names.getDescriptionText(concept));
            assertTrue(names.getDescription(concept).get().active(), "the description given is active");
        }
        assertEquals(Optional.of("Lung part"), usEnglishAllowingRetired().getRegularDescriptionText(concept),
                "asked for the regular name alone, the retired one is all there is");
        assertEquals(Optional.empty(), usEnglishActiveOnly().getRegularDescriptionText(concept));
    }

    /**
     * "Counselling not wanted" stays active for British English. Its US English member was retired when
     * "Counseling not wanted" became the US preferred name; the retired member is not a US preference.
     */
    @Test
    void aRetiredDialectMemberIsNoPreferenceForAnActiveDescription() {
        assertTrue(description(COUNSELING_NOT_WANTED, "Counselling not wanted").active(), "the British spelling is active");
        assertEquals(Optional.of("Counseling not wanted"),
                usEnglishAllowingRetired().getRegularDescriptionText(nid(COUNSELING_NOT_WANTED)));
        LanguageCalculatorWithCache british = LanguageCalculatorWithCache.getCalculator(Coordinates.Stamp.DevelopmentLatest(),
                Lists.immutable.of(Coordinates.Language.GbEnglishPreferredName()));
        assertEquals(Optional.of("Counselling not wanted"), british.getRegularDescriptionText(nid(COUNSELING_NOT_WANTED)),
                "British English keeps its own preferred name");
    }

    @Test
    void anActiveFullyQualifiedNameIsGivenAheadOfARetiredOne() {
        LanguageCalculatorWithCache names = usEnglishAllowingRetired();
        assertEquals(Optional.of("Product containing aspirin (medicinal product)"),
                names.getFullyQualifiedNameText(nid(ASPIRIN_PRODUCT)));
        assertEquals(Optional.of("Aspirin-containing product"), names.getRegularDescriptionText(nid(ASPIRIN_PRODUCT)));
    }

    /**
     * Nothing is taken away from retired content: a concept whose names are all retired is still named,
     * by the one its retired member marked preferred, and only where retired versions are allowed.
     */
    @Test
    void aConceptWithOnlyRetiredNamesKeepsTheOneThatWasPreferred() {
        assertEquals(Optional.of("Cardiac structure"),
                usEnglishAllowingRetired().getRegularDescriptionText(nid(RETIRED_CONCEPT)));
        assertEquals(Optional.empty(), usEnglishActiveOnly().getRegularDescriptionText(nid(RETIRED_CONCEPT)),
                "a view of active versions only reads no retired name");
    }

    @Test
    void sortByStatePutsAnActiveVersionAheadOfARetiredOne() {
        SemanticEntityVersion retired = description(COUNT, "Number");
        SemanticEntityVersion active = description(COUNT, "Count");
        Latest<SemanticEntityVersion> both = new Latest<>(retired);
        both.addLatest(active);
        both.sortByState();
        assertEquals("Count", both.get().fieldValues().get(1), "the active version is first");
        assertEquals(1, both.contradictions().size());
        assertEquals("Number", both.contradictions().getOnly().fieldValues().get(1), "the retired version is kept, after it");
    }

    /** The concept has this name by its text, by its regular name, and by the description given, which is active. */
    private static void assertNamed(LanguageCalculator names, String sctid, String name, String view) {
        long concept = nid(sctid);
        assertEquals(Optional.of(name), names.getDescriptionText(concept), view + ", getDescriptionText of " + sctid);
        assertEquals(Optional.of(name), names.getRegularDescriptionText(concept), view + ", getRegularDescriptionText of " + sctid);
        Latest<SemanticEntityVersion> description = names.getDescription(concept);
        assertTrue(description.isPresent(), view + ", getDescription of " + sctid);
        assertEquals(name, description.get().fieldValues().get(1), view + ", getDescription of " + sctid);
        assertTrue(description.get().active(), view + ", the description given for " + sctid + " is active");
    }

    private static LanguageCalculatorWithCache usEnglishAllowingRetired() {
        LanguageCoordinateRecord usEnglish = Coordinates.Language.UsEnglishRegularName();
        return LanguageCalculatorWithCache.getCalculator(Coordinates.Stamp.DevelopmentLatest(), Lists.immutable.of(usEnglish));
    }

    private static LanguageCalculatorWithCache usEnglishActiveOnly() {
        LanguageCoordinateRecord usEnglish = Coordinates.Language.UsEnglishRegularName();
        return LanguageCalculatorWithCache.getCalculator(Coordinates.Stamp.DevelopmentLatestActiveOnly(), Lists.immutable.of(usEnglish));
    }

    private static long nid(String sctid) {
        return PrimitiveData.nid(PublicIds.of(UuidUtil.fromSNOMED(sctid)));
    }

    /** The latest version, active or retired, of the concept's description with this text. */
    private static SemanticEntityVersion description(String sctid, String text) {
        StampCalculator stamps = Calculators.Stamp.DevelopmentLatest();
        List<SemanticEntity<SemanticEntityVersion>> descriptions = EntityService.get()
                .semanticsForComponentOfPattern(nid(sctid), KernelPattern.DESCRIPTION_PATTERN.nid()).toList();
        for (SemanticEntity<SemanticEntityVersion> description : descriptions) {
            Latest<SemanticEntityVersion> latest = stamps.latest(description);
            if (latest.isPresent() && text.equals(latest.get().fieldValues().get(1))) {
                return latest.get();
            }
        }
        throw new AssertionError("no description \"" + text + "\" on " + sctid);
    }

    private Path writeRelease(Path root) throws IOException {
        Path terminology = Files.createDirectories(root.resolve("Full/Terminology"));
        Path language = Files.createDirectories(root.resolve("Full/Refset/Language"));
        write(terminology.resolve("sct2_Concept_Full_INT_20250801.txt"),
                "id\teffectiveTime\tactive\tmoduleId\tdefinitionStatusId",
                concept(COUNT, "20040731", true),
                concept(COUNSELING_NOT_WANTED, "20020131", true),
                concept(ASPIRIN_PRODUCT, "20020131", true),
                concept(RETIRED_CONCEPT, "20020131", true),
                concept(RETIRED_CONCEPT, "20180731", false),
                concept(NO_ACTIVE_REGULAR_NAME, "20020131", true));
        write(terminology.resolve("sct2_Description_Full-en_INT_20250801.txt"),
                "id\teffectiveTime\tactive\tmoduleId\tconceptId\tlanguageCode\ttypeId\tterm\tcaseSignificanceId",
                // Renamed twice: "Number" until 2018, "Count of entities" until 2025, "Count" since.
                description("200001011", "20040731", true, COUNT, FSN, "Count of entities (property) (qualifier value)"),
                description("200002011", "20040731", true, COUNT, SYNONYM, "Number"),
                description("200002011", "20180731", false, COUNT, SYNONYM, "Number"),
                description("200003011", "20180731", true, COUNT, SYNONYM, "Count of entities"),
                description("200004011", "20250801", true, COUNT, SYNONYM, "Count"),
                // A British spelling that stays, and a US spelling added later.
                description("200011011", "20020131", true, COUNSELING_NOT_WANTED, FSN, "Counseling not wanted (situation)"),
                description("200012011", "20020131", true, COUNSELING_NOT_WANTED, SYNONYM, "Counselling not wanted"),
                description("200013011", "20030731", true, COUNSELING_NOT_WANTED, SYNONYM, "Counseling not wanted"),
                // A fully qualified name retired for another, with its regular name.
                description("200021011", "20020131", true, ASPIRIN_PRODUCT, FSN, "Aspirin (substance)"),
                description("200021011", "20170731", false, ASPIRIN_PRODUCT, FSN, "Aspirin (substance)"),
                description("200022011", "20170731", true, ASPIRIN_PRODUCT, FSN, "Product containing aspirin (medicinal product)"),
                description("200023011", "20020131", true, ASPIRIN_PRODUCT, SYNONYM, "Aspirin"),
                description("200023011", "20170731", false, ASPIRIN_PRODUCT, SYNONYM, "Aspirin"),
                description("200024011", "20170731", true, ASPIRIN_PRODUCT, SYNONYM, "Aspirin-containing product"),
                // A retired concept whose names are retired: the acceptable one first, the preferred one after it.
                description("200031011", "20020131", true, RETIRED_CONCEPT, SYNONYM, "Heart part"),
                description("200031011", "20180731", false, RETIRED_CONCEPT, SYNONYM, "Heart part"),
                description("200032011", "20020131", true, RETIRED_CONCEPT, SYNONYM, "Cardiac structure"),
                description("200032011", "20180731", false, RETIRED_CONCEPT, SYNONYM, "Cardiac structure"),
                // Made for the test: an active concept whose only regular name is retired.
                description("200041011", "20020131", true, NO_ACTIVE_REGULAR_NAME, SYNONYM, "Lung part"),
                description("200041011", "20180731", false, NO_ACTIVE_REGULAR_NAME, SYNONYM, "Lung part"),
                description("200042011", "20020131", true, NO_ACTIVE_REGULAR_NAME, FSN, "Lung structure (body structure)"));
        write(language.resolve("der2_cRefset_LanguageFull-en_INT_20250801.txt"),
                String.join("\r\n", List.of(
                        "id\teffectiveTime\tactive\tmoduleId\trefsetId\treferencedComponentId\tacceptabilityId",
                        members("200001011", List.of(US, GB), "20040731:1:" + PREFERRED),
                        members("200002011", List.of(US, GB), "20040731:1:" + PREFERRED, "20180731:0:" + PREFERRED),
                        members("200003011", List.of(US, GB), "20180731:1:" + PREFERRED, "20250801:1:" + ACCEPTABLE),
                        members("200004011", List.of(US, GB), "20250801:1:" + PREFERRED),
                        members("200011011", List.of(US, GB), "20020131:1:" + PREFERRED),
                        members("200012011", List.of(US), "20020131:1:" + PREFERRED, "20030731:0:" + PREFERRED),
                        members("200012011", List.of(GB), "20020131:1:" + PREFERRED),
                        members("200013011", List.of(US), "20030731:1:" + PREFERRED),
                        members("200021011", List.of(US, GB), "20020131:1:" + PREFERRED, "20170731:0:" + PREFERRED),
                        members("200022011", List.of(US, GB), "20170731:1:" + PREFERRED),
                        members("200023011", List.of(US, GB), "20020131:1:" + PREFERRED, "20170731:0:" + PREFERRED),
                        members("200024011", List.of(US, GB), "20170731:1:" + PREFERRED),
                        members("200031011", List.of(US, GB), "20020131:1:" + ACCEPTABLE, "20180731:0:" + ACCEPTABLE),
                        members("200032011", List.of(US, GB), "20020131:1:" + PREFERRED, "20180731:0:" + PREFERRED),
                        members("200041011", List.of(US, GB), "20020131:1:" + PREFERRED, "20180731:0:" + PREFERRED),
                        members("200042011", List.of(US, GB), "20020131:1:" + PREFERRED))));
        write(terminology.resolve("sct2_sRefset_OWLExpressionFull_INT_20250801.txt"),
                "id\teffectiveTime\tactive\tmoduleId\trefsetId\treferencedComponentId\towlExpression",
                "00000000-0000-4000-8000-000000000001\t20020131\t1\t" + CORE + "\t762103008\t734147008"
                        + "\tOntology(<http://snomed.info/sct/900000000000207008>)");
        return root;
    }

    private static String concept(String sctid, String effectiveTime, boolean active) {
        return sctid + "\t" + effectiveTime + "\t" + (active ? 1 : 0) + "\t" + CORE + "\t" + PRIMITIVE;
    }

    private static String description(String id, String effectiveTime, boolean active, String concept, String type, String term) {
        return id + "\t" + effectiveTime + "\t" + (active ? 1 : 0) + "\t" + CORE + "\t" + concept + "\ten\t" + type + "\t" + term
                + "\t" + NOT_CASE_SENSITIVE;
    }

    /**
     * The rows of one member for each reference set named: one row for each version, written
     * {@code effectiveTime:active:acceptabilityId}.
     */
    private String members(String descriptionId, List<String> referenceSets, String... versions) {
        List<String> rows = new java.util.ArrayList<>();
        for (String referenceSet : referenceSets) {
            String memberId = String.format("00000000-0000-4000-8000-%012d", 1000 + ++memberCount);
            for (String version : versions) {
                String[] part = version.split(":");
                rows.add(memberId + "\t" + part[0] + "\t" + part[1] + "\t" + CORE + "\t" + referenceSet + "\t" + descriptionId + "\t" + part[2]);
            }
        }
        return String.join("\r\n", rows);
    }

    private static void write(Path file, String... lines) throws IOException {
        Files.writeString(file, String.join("\r\n", lines) + "\r\n");
    }
}
