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
import dev.ikm.tinkar.importer.ImportException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What the importer reads of a GSRS substance record: its UUID, whether it is a primary
 * definition or an alternative definition of another substance, its class, its UNII when it has
 * one, its names, its codes, its relationships to other substances and, for a chemical, its
 * structure. The rest of the record (moieties, properties, ...) is not read.
 *
 * @param uuid           the UUID GSRS gives the substance
 * @param primary        true for a primary definition; false for an alternative definition, which
 *                       defines another substance a second way
 * @param substanceClass the class as GSRS names it ({@code chemical}, {@code nucleicAcid}, ...)
 * @param unii           the UNII ({@code approvalID}), which only approved substances have
 * @param names          the names, in record order
 * @param codes          the codes, in record order
 * @param structure      the structure, which only chemicals have
 * @param relationships  the relationships to other substances, in record order
 */
public record Substance(UUID uuid, boolean primary, String substanceClass, Optional<String> unii, List<Name> names,
                        List<Code> codes, Optional<Structure> structure, List<Relationship> relationships) {

    /** The GSRS type of a name that is a code, such as a manufacturer's research code. */
    public static final String CODE_NAME_TYPE = "cd";

    /** The code system of the UNII, which the importer writes from {@code approvalID} already. */
    public static final String UNII_CODE_SYSTEM = "FDA UNII";

    /** The GSRS type of a code that identifies the substance itself. */
    public static final String PRIMARY_CODE_TYPE = "PRIMARY";

    /**
     * One of a substance's codes: its identifier in another system.
     *
     * @param uuid       the UUID GSRS gives the code, stable across releases
     * @param system     the code system, as GSRS names it ({@code CAS}, {@code RXCUI}, ...)
     * @param code       the code
     * @param type       the GSRS code type: {@code PRIMARY} for the substance's own code in the
     *                   system; others, such as {@code CONCEPT} (a category the substance falls
     *                   under) or {@code SUPERSEDED}, say something else
     * @param deprecated true when GSRS marks the code deprecated
     */
    public record Code(UUID uuid, String system, String code, String type, boolean deprecated) {

        /**
         * Validates.
         */
        public Code {
            Objects.requireNonNull(uuid, "uuid");
            Objects.requireNonNull(system, "system");
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(type, "type");
        }

        /**
         * Why the code is not written as an identifier of its substance, if it is not: the UNII,
         * which is written already; a deprecated code; or a code whose type says something other
         * than that it identifies the substance.
         *
         * @return the reason, empty for a code written
         */
        public Optional<String> leftOut() {
            if (UNII_CODE_SYSTEM.equals(system)) {
                return Optional.of("UNII, written from the approval ID");
            }
            if (deprecated) {
                return Optional.of("deprecated");
            }
            if (!PRIMARY_CODE_TYPE.equals(type)) {
                return Optional.of("type " + type);
            }
            return Optional.empty();
        }
    }

    /**
     * One of a substance's relationships to another substance, as the substance's record states it.
     * GSRS names the type from the other substance to this one: on a record, {@code X->Y} says the
     * related substance is the X and this substance the Y, so a salt's record states
     * {@code PARENT->SALT/SOLVATE} to its parent. A type without an arrow, such as
     * {@code ACTIVE MOIETY}, says what the related substance is to this one.
     *
     * @param uuid       the UUID GSRS gives the relationship, stable across releases
     * @param type       the type, as GSRS names it
     * @param related    the UUID GSRS gives the related substance
     * @param deprecated true when GSRS marks the relationship deprecated
     */
    public record Relationship(UUID uuid, String type, UUID related, boolean deprecated) {

        /** The type of a relationship to an alternative definition, which the importer does not write. */
        public static final String SUB_ALTERNATE_TYPE = "SUBSTANCE->SUB_ALTERNATE";

        /**
         * Validates.
         */
        public Relationship {
            Objects.requireNonNull(uuid, "uuid");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(related, "related");
        }

        /**
         * Why the relationship is not written, if it is not: a deprecated relationship, or one to
         * an alternative definition.
         *
         * @return the reason, empty for a relationship written
         */
        public Optional<String> leftOut() {
            if (deprecated) {
                return Optional.of("deprecated");
            }
            if (SUB_ALTERNATE_TYPE.equals(type)) {
                return Optional.of("to an alternative definition");
            }
            return Optional.empty();
        }
    }

    /**
     * A chemical's structure, as GSRS defines it: the molecule as a whole, every moiety together.
     * The molfile, which draws the same molecule, and the moieties, the molecule's separate parts,
     * are not read.
     *
     * @param smiles          the molecule in SMILES
     * @param formula         the molecular formula, as GSRS writes it ({@code C6H6O24P6.9Na.3H})
     * @param charge          the net charge
     * @param molecularWeight the molecular weight, exactly as GSRS gives it
     * @param stereochemistry the stereochemistry, as GSRS names it ({@code ACHIRAL}, {@code ABSOLUTE},
     *                        {@code RACEMIC}, ...)
     * @param opticalActivity the optical activity, as GSRS names it ({@code UNSPECIFIED}, {@code (+)},
     *                        ...)
     */
    public record Structure(String smiles, String formula, int charge, BigDecimal molecularWeight,
                            String stereochemistry, String opticalActivity) {

        /**
         * Validates.
         */
        public Structure {
            Objects.requireNonNull(smiles, "smiles");
            Objects.requireNonNull(formula, "formula");
            Objects.requireNonNull(molecularWeight, "molecularWeight");
            Objects.requireNonNull(stereochemistry, "stereochemistry");
            Objects.requireNonNull(opticalActivity, "opticalActivity");
        }

        /**
         * Reads a record's structure.
         *
         * @param uuid      the record's UUID, for messages
         * @param structure the record's {@code structure}
         * @return the structure
         * @throws ImportException when a field is missing, or the charge or molecular weight is not a
         *                         number
         */
        static Structure of(String uuid, JsonNode structure) {
            JsonNode charge = structure.get("charge");
            if (charge == null || !charge.canConvertToInt() || !charge.isIntegralNumber()) {
                throw new ImportException("GSRS record " + uuid + " has a structure with no whole-number charge");
            }
            String molecularWeight = required(uuid, structure, "mwt");
            try {
                return new Structure(required(uuid, structure, "smiles"), required(uuid, structure, "formula"),
                        charge.intValue(), new BigDecimal(molecularWeight),
                        required(uuid, structure, "stereochemistry"), required(uuid, structure, "opticalActivity"));
            } catch (NumberFormatException e) {
                throw new ImportException("GSRS record " + uuid + " has a structure whose mwt is not a number: "
                        + molecularWeight, e);
            }
        }

        private static String required(String uuid, JsonNode structure, String field) {
            return text(structure, field).orElseThrow(() ->
                    new ImportException("GSRS record " + uuid + " has a structure with no " + field));
        }
    }

    /**
     * One of a substance's names.
     *
     * @param uuid        the UUID GSRS gives the name, stable across releases
     * @param name        the name, as GSRS spells it
     * @param type        the GSRS name type: {@code of} official, {@code cn} common, {@code sys}
     *                    systematic, {@code bn} brand, {@code cd} code, ...; empty when the record
     *                    gives none
     * @param languages   the languages GSRS tags the name with, as it spells them ({@code en}, ...)
     * @param displayName true for the name GSRS shows the substance by
     */
    public record Name(UUID uuid, String name, String type, List<String> languages, boolean displayName) {

        /**
         * Validates and copies.
         */
        public Name {
            Objects.requireNonNull(uuid, "uuid");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(type, "type");
            languages = List.copyOf(Objects.requireNonNull(languages, "languages"));
        }

        /**
         * Whether GSRS types the name as a code.
         *
         * @return true for a code name
         */
        public boolean code() {
            return CODE_NAME_TYPE.equals(type);
        }

        /**
         * Whether GSRS tags the name with a language other than English. The importer writes every
         * name in English; this tells the few it should not have.
         *
         * @return true when a language other than English is tagged
         */
        public boolean taggedOtherThanEnglish() {
            return languages.stream().anyMatch(language -> !language.equals("en") && !language.equalsIgnoreCase("English"));
        }
    }

    /**
     * Validates and copies.
     */
    public Substance {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(substanceClass, "substanceClass");
        Objects.requireNonNull(unii, "unii");
        names = List.copyOf(Objects.requireNonNull(names, "names"));
        codes = List.copyOf(Objects.requireNonNull(codes, "codes"));
        Objects.requireNonNull(structure, "structure");
        relationships = List.copyOf(Objects.requireNonNull(relationships, "relationships"));
    }

    /**
     * Reads a record.
     *
     * @param record the record's JSON, as the dump holds it
     * @return the substance
     * @throws ImportException when the record has no UUID, definition type or class, a name has no
     *                         text or no UUID, a code has no UUID, system or code, a structure
     *                         lacks a field, or a relationship has no UUID, type or related substance
     */
    public static Substance of(JsonNode record) {
        String uuid = text(record, "uuid").orElseThrow(() -> new ImportException("A GSRS record has no uuid"));
        String definitionType = text(record, "definitionType").orElseThrow(() ->
                new ImportException("GSRS record " + uuid + " has no definitionType"));
        String substanceClass = text(record, "substanceClass").orElseThrow(() ->
                new ImportException("GSRS record " + uuid + " has no substanceClass"));
        List<Name> names = new ArrayList<>();
        for (JsonNode name : record.path("names")) {
            String text = text(name, "name").orElseThrow(() ->
                    new ImportException("GSRS record " + uuid + " has a name with no text"));
            String nameUuid = text(name, "uuid").orElseThrow(() ->
                    new ImportException("GSRS record " + uuid + " has a name with no uuid: " + text));
            List<String> languages = new ArrayList<>();
            for (JsonNode language : name.path("languages")) {
                if (language.isTextual() && !language.asText().isBlank()) {
                    languages.add(language.asText().strip());
                }
            }
            try {
                names.add(new Name(UUID.fromString(nameUuid), text, text(name, "type").orElse(""), languages,
                        name.path("displayName").asBoolean(false)));
            } catch (IllegalArgumentException e) {
                throw new ImportException("GSRS record " + uuid + " has a name whose uuid is not a UUID: " + nameUuid, e);
            }
        }
        List<Code> codes = new ArrayList<>();
        for (JsonNode code : record.path("codes")) {
            String system = text(code, "codeSystem").orElseThrow(() ->
                    new ImportException("GSRS record " + uuid + " has a code with no codeSystem"));
            String value = text(code, "code").orElseThrow(() ->
                    new ImportException("GSRS record " + uuid + " has a " + system + " code with no code"));
            String codeUuid = text(code, "uuid").orElseThrow(() ->
                    new ImportException("GSRS record " + uuid + " has a code with no uuid: " + system + " " + value));
            try {
                codes.add(new Code(UUID.fromString(codeUuid), system, value, text(code, "type").orElse(""),
                        code.path("deprecated").asBoolean(false)));
            } catch (IllegalArgumentException e) {
                throw new ImportException("GSRS record " + uuid + " has a code whose uuid is not a UUID: " + codeUuid, e);
            }
        }
        List<Relationship> relationships = new ArrayList<>();
        for (JsonNode relationship : record.path("relationships")) {
            String relationshipUuid = text(relationship, "uuid").orElseThrow(() ->
                    new ImportException("GSRS record " + uuid + " has a relationship with no uuid"));
            String type = text(relationship, "type").orElseThrow(() ->
                    new ImportException("GSRS record " + uuid + " has relationship " + relationshipUuid + " with no type"));
            String related = text(relationship.path("relatedSubstance"), "refuuid").orElseThrow(() ->
                    new ImportException("GSRS record " + uuid + " has relationship " + relationshipUuid
                            + " with no related substance"));
            try {
                relationships.add(new Relationship(UUID.fromString(relationshipUuid), type, UUID.fromString(related),
                        relationship.path("deprecated").asBoolean(false)));
            } catch (IllegalArgumentException e) {
                throw new ImportException("GSRS record " + uuid + " has relationship " + relationshipUuid
                        + " whose uuid or related substance is not a UUID", e);
            }
        }
        JsonNode structure = record.get("structure");
        Optional<Structure> read = structure == null || !structure.isObject() ? Optional.empty()
                : Optional.of(Structure.of(uuid, structure));
        try {
            return new Substance(UUID.fromString(uuid), switch (definitionType) {
                case "PRIMARY" -> true;
                case "ALTERNATIVE" -> false;
                default -> throw new ImportException("GSRS record " + uuid + " has definitionType " + definitionType
                        + ", neither PRIMARY nor ALTERNATIVE");
            }, substanceClass, text(record, "approvalID"), names, codes, read, relationships);
        } catch (IllegalArgumentException e) {
            throw new ImportException("GSRS record has a uuid that is not a UUID: " + uuid, e);
        }
    }

    /**
     * The name the substance is shown by: the name GSRS shows it by, else its first name. Some
     * records name no display name, and a few have no names at all.
     *
     * @return the name, empty when the substance has none
     */
    public Optional<Name> shown() {
        return names.stream().filter(Name::displayName).findFirst().or(() -> names.stream().findFirst());
    }

    /**
     * The name the substance is known by: the name it is {@linkplain #shown() shown by}, else its
     * UNII, else its GSRS UUID.
     *
     * @return the name
     */
    public String name() {
        return shown().map(Name::name).or(() -> unii).orElse(uuid.toString());
    }

    /**
     * Whether the name the substance is known by is one of its names; false when it falls back to
     * the UNII or UUID.
     *
     * @return true when the substance has a name
     */
    public boolean named() {
        return !names.isEmpty();
    }

    /**
     * The names written beside the name the substance is shown by, in record order: every other
     * name, except {@linkplain Name#code() codes}, which are identifiers rather than names, and a
     * name spelled exactly as one before it (or as the shown name). Names differing only in case,
     * or in a bracketed source such as {@code [USAN]}, are kept, as GSRS keeps them.
     *
     * @return the other names
     */
    public List<Name> otherNames() {
        Optional<Name> shown = shown();
        Set<String> spelled = new HashSet<>();
        shown.ifPresent(name -> spelled.add(name.name()));
        List<Name> others = new ArrayList<>();
        for (Name name : names) {
            if (shown.isPresent() && name == shown.get() || name.code()) {
                continue;
            }
            if (spelled.add(name.name())) {
                others.add(name);
            }
        }
        return others;
    }

    /**
     * The names, other than the one the substance is shown by, GSRS types as codes, in record
     * order. They are not written as names.
     *
     * @return the code names
     */
    public List<Name> codeNames() {
        Optional<Name> shown = shown();
        return names.stream().filter(name -> !(shown.isPresent() && name == shown.get())).filter(Name::code).toList();
    }

    /**
     * The {@linkplain #codeNames() code names} written as identifiers: each, in record order,
     * except one spelled exactly as one before it.
     *
     * @return the code names written
     */
    public List<Name> codeNameIdentifiers() {
        Set<String> spelled = new HashSet<>();
        return codeNames().stream().filter(name -> spelled.add(name.name())).toList();
    }

    /**
     * The codes written as identifiers, in record order: each code that is not
     * {@linkplain Code#leftOut() left out}, except one with the same system and code as one before it.
     *
     * @return the codes written
     */
    public List<Code> identifierCodes() {
        Set<String> seen = new HashSet<>();
        return codes.stream().filter(code -> code.leftOut().isEmpty())
                .filter(code -> seen.add(code.system() + "|" + code.code())).toList();
    }

    /**
     * The codes not written, counted by why: each {@linkplain Code#leftOut() reason}, and
     * {@code repeat} for a code written already under the same system.
     *
     * @return the counts, in the order the reasons first occur
     */
    public Map<String, Long> codesLeftOut() {
        Map<String, Long> leftOut = new LinkedHashMap<>();
        codes.forEach(code -> code.leftOut().ifPresent(reason -> leftOut.merge(reason, 1L, Long::sum)));
        long written = codes.stream().filter(code -> code.leftOut().isEmpty()).count();
        long repeats = written - identifierCodes().size();
        if (repeats > 0) {
            leftOut.put("repeat", repeats);
        }
        return leftOut;
    }

    private static Optional<String> text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? Optional.empty()
                : Optional.of(value.asText().strip()).filter(text -> !text.isEmpty());
    }
}
