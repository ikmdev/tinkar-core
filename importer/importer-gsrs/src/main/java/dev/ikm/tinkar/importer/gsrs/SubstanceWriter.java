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

import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.util.uuid.UuidT5Generator;
import dev.ikm.tinkar.entity.builder.ActiveStamp;
import dev.ikm.tinkar.entity.builder.Stamp;
import dev.ikm.tinkar.importer.ImportException;
import dev.ikm.tinkar.importer.StoreWriter;
import dev.ikm.tinkar.importer.StoreWriter.FieldDefinition;
import dev.ikm.tinkar.importer.gsrs.GsrsTerms.KnownSource;
import dev.ikm.tinkar.importer.gsrs.GsrsTerms.Shared;
import dev.ikm.tinkar.importer.gsrs.GsrsTerms.SharedPattern;
import dev.ikm.tinkar.terms.ConceptFacade;
import dev.ikm.tinkar.terms.EntityProxy;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import dev.ikm.tinkar.terms.PatternFacade;
import org.eclipse.collections.api.factory.Lists;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Writes GSRS substances into the store, one substance at a time, through the {@link StoreWriter}.
 *
 * <p>Before the first substance, the importer's own concepts ({@link Shared}): its module under
 * the starter set's Module, its author under User, its root under the root vertex, Substance under
 * the root, a concept per substance class under Substance, and the UNII and GSRS UUID identifier
 * and GSRS code name identifier sources under Identifier Source, and the meanings and purposes of
 * its patterns under Model concept (but Substance relationship type, under the root); then its
 * patterns, chemical structure and substance relationship. Each is named by a fully qualified and a
 * regular name. An identifier source per GSRS code system is written, the same way, before
 * the first code in it; a code system another knowledge base already has a source for (a
 * {@link KnownSource}, such as RxNorm's RxCUI) is written under that source instead.
 *
 * <p>Per substance: a concept, named in full by the name GSRS shows it by with the semantic tag
 * {@code (GSRS substance)} and by that name alone (preferred); also named by each of its
 * {@linkplain Substance#otherNames() other names} (acceptable), each identified by the UUID GSRS
 * gives the name; identified by its GSRS UUID and, when it has one, its UNII; and stated a kind of
 * its class. Every name is written in English, as all but a handful of GSRS names are tagged.
 * Identified, too, by each of its {@linkplain Substance#identifierCodes() codes} in other systems,
 * each under its code system's identifier source and identified by the UUID GSRS gives the code,
 * and by each of its {@linkplain Substance#codeNameIdentifiers() code names}, under GSRS code
 * name. A code whose type says something other than that it identifies the substance is
 * {@linkplain Substance#codesLeftOut() counted and left out}. A chemical's
 * {@linkplain Substance.Structure structure} is written as one {@link SharedPattern#CHEMICAL_STRUCTURE}
 * semantic about it. Its moieties are not written yet.
 *
 * <p>After every substance: each substance's {@linkplain Substance.Relationship relationships}, as
 * its record states them, one {@link SharedPattern#SUBSTANCE_RELATIONSHIP} semantic each, its type
 * a concept under Substance relationship type written before the type's first relationship. A
 * relationship is written only when the substance it reaches was written, so none refers to a
 * substance the import does not have; the rest, and those {@linkplain Substance.Relationship#leftOut()
 * left out}, are counted.
 *
 * <p>Every version is written under one stamp: the release date at noon UTC, GSRS's author and
 * module, the import's path.
 */
final class SubstanceWriter {

    private static final Logger LOG = LoggerFactory.getLogger(SubstanceWriter.class);

    private final StoreWriter writer;
    private final UUID namespace;
    private final Stamp stamp;
    private final Map<String, Long> byClass = new TreeMap<>();
    private final Map<String, ConceptFacade> codeSystems = new HashMap<>();
    private final Map<String, Long> codesBySystem = new TreeMap<>();
    private final Map<String, Long> codesLeftOut = new TreeMap<>();
    private final PatternFacade chemicalStructure;
    private long structures;
    private final PatternFacade substanceRelationship;
    private final Map<String, ConceptFacade> relationshipTypes = new HashMap<>();
    private final Set<UUID> substancesWritten = new HashSet<>();
    private final List<PendingRelationship> pendingRelationships = new ArrayList<>();
    private final Map<String, Long> relationshipsLeftOut = new TreeMap<>();
    private long relationships;

    /** A relationship held until every substance is written: the substance stating it, and it. */
    private record PendingRelationship(UUID substanceUuid, long substanceNid, Substance.Relationship relationship) {
    }
    private long codeNameIdentifiers;
    private long codeNameRepeats;
    private long substances;
    private long uniiIdentifiers;
    private long unnamed;
    private long otherNames;
    private long codeNames;
    private long duplicateNames;
    private long otherLanguageNames;
    private boolean sharedWritten;

    /**
     * A writer for one import.
     *
     * @param writer      the store writer every write goes through
     * @param namespace   the namespace identities are minted in
     * @param path        the path every stamp is on
     * @param releaseTime the release date, epoch milliseconds: the time of every stamp
     */
    SubstanceWriter(StoreWriter writer, UUID namespace, ConceptFacade path, long releaseTime) {
        this.writer = writer;
        this.namespace = namespace;
        this.stamp = new ActiveStamp(releaseTime, Shared.AUTHOR.concept(namespace), Shared.MODULE.concept(namespace), path);
        this.chemicalStructure = SharedPattern.CHEMICAL_STRUCTURE.pattern(namespace);
        this.substanceRelationship = SharedPattern.SUBSTANCE_RELATIONSHIP.pattern(namespace);
    }

    /**
     * What was written, in the order reported.
     *
     * @return the counts
     */
    Map<String, Long> details() {
        Map<String, Long> details = new LinkedHashMap<>();
        details.put("shared concepts", (long) Shared.values().length);
        details.put("shared patterns", (long) SharedPattern.values().length);
        details.put("substances", substances);
        byClass.forEach((substanceClass, count) -> details.put("substances: " + substanceClass, count));
        details.put("UNII identifiers", uniiIdentifiers);
        details.put("substances named by UNII or UUID", unnamed);
        details.put("other names", otherNames);
        details.put("code names left out", codeNames);
        details.put("duplicate names left out", duplicateNames);
        details.put("names tagged other than English, written in English", otherLanguageNames);
        details.put("code systems", (long) codeSystems.size());
        details.put("codes", codesBySystem.values().stream().mapToLong(Long::longValue).sum());
        codesBySystem.forEach((system, count) -> details.put("codes: " + system, count));
        codesLeftOut.forEach((reason, count) -> details.put("codes left out: " + reason, count));
        details.put("code names written as identifiers", codeNameIdentifiers);
        details.put("code names left out as repeats", codeNameRepeats);
        details.put("chemical structures", structures);
        details.put("relationship types", (long) relationshipTypes.size());
        details.put("relationships", relationships);
        relationshipsLeftOut.forEach((reason, count) -> details.put("relationships left out: " + reason, count));
        return details;
    }

    /**
     * Writes the importer's own concepts and then its patterns, once.
     */
    void shared() {
        if (sharedWritten) {
            return;
        }
        sharedWritten = true;
        for (Shared shared : Shared.values()) {
            UUID uuid = shared.uuid(namespace);
            long nid = writer.concept(stamp, PublicIds.of(uuid));
            describe(nid, uuid, shared.fullyQualifiedName(), shared.regularName());
            writer.statedParent(stamp, PublicIds.of(uuid), shared.parent(namespace));
        }
        UUID patternUuid = SharedPattern.CHEMICAL_STRUCTURE.uuid(namespace);
        long patternNid = writer.pattern(stamp, PublicIds.of(patternUuid),
                Shared.STRUCTURED_SUBSTANCE.concept(namespace), Shared.STRUCTURAL_DEFINITION.concept(namespace), List.of(
                        field(Shared.SMILES, Shared.ATOM_CONNECTIVITY, KernelConcept.STRING),
                        field(Shared.MOLECULAR_FORMULA, Shared.ELEMENTAL_COMPOSITION, KernelConcept.STRING),
                        field(Shared.NET_CHARGE, Shared.IONIC_STATE, KernelConcept.INTEGER_FIELD),
                        field(Shared.MOLECULAR_WEIGHT, Shared.MOLECULAR_MASS, KernelConcept.DECIMAL_FIELD),
                        field(Shared.STEREOCHEMISTRY, Shared.SPATIAL_ARRANGEMENT, KernelConcept.STRING),
                        field(Shared.OPTICAL_ACTIVITY, Shared.LIGHT_ROTATION, KernelConcept.STRING)));
        describe(patternNid, patternUuid, SharedPattern.CHEMICAL_STRUCTURE.fullyQualifiedName(),
                SharedPattern.CHEMICAL_STRUCTURE.regularName());
        UUID relationshipUuid = SharedPattern.SUBSTANCE_RELATIONSHIP.uuid(namespace);
        long relationshipNid = writer.pattern(stamp, PublicIds.of(relationshipUuid),
                Shared.RELATING_SUBSTANCE.concept(namespace), Shared.SUBSTANCE_CONNECTION.concept(namespace), List.of(
                        field(Shared.RELATIONSHIP_TYPE, Shared.RELATIONSHIP_KIND, KernelConcept.COMPONENT_FIELD),
                        field(Shared.RELATED_SUBSTANCE, Shared.RELATIONSHIP_TARGET, KernelConcept.COMPONENT_FIELD)));
        describe(relationshipNid, relationshipUuid, SharedPattern.SUBSTANCE_RELATIONSHIP.fullyQualifiedName(),
                SharedPattern.SUBSTANCE_RELATIONSHIP.regularName());
    }

    private FieldDefinition field(Shared meaning, Shared purpose, ConceptFacade dataType) {
        return new FieldDefinition(meaning.concept(namespace), purpose.concept(namespace), dataType);
    }

    /**
     * Writes a primary substance.
     *
     * @param substance the substance
     * @throws ImportException when the substance is an alternative definition, or of a class this
     *                         importer does not know
     */
    void substance(Substance substance) {
        if (!substance.primary()) {
            throw new ImportException("GSRS record " + substance.uuid() + " is an alternative definition, not a substance");
        }
        Shared substanceClass = Shared.ofSubstanceClass(substance.substanceClass()).orElseThrow(() ->
                new ImportException("GSRS record " + substance.uuid() + " is of class " + substance.substanceClass()
                        + ", which this importer does not know"));
        shared();
        UUID uuid = GsrsTerms.substanceUuid(namespace, substance.uuid());
        long nid = writer.concept(stamp, PublicIds.of(uuid));
        String name = substance.name();
        describe(nid, uuid, name + " (GSRS substance)", name);
        List<Substance.Name> others = substance.otherNames();
        for (Substance.Name other : others) {
            writer.describe(stamp, nid, UuidT5Generator.get(uuid, "name|" + other.uuid()), other.name(),
                    KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE, GsrsTerms.ACCEPTABLE);
        }
        long codes = substance.codeNames().size();
        otherNames += others.size();
        codeNames += codes;
        duplicateNames += Math.max(0, substance.names().size() - (substance.named() ? 1 : 0) - codes - others.size());
        otherLanguageNames += substance.names().stream().filter(Substance.Name::taggedOtherThanEnglish).count();
        writer.semantic(stamp, PublicIds.of(UuidT5Generator.get(uuid, "gsrs uuid")), KernelPattern.IDENTIFIER_PATTERN,
                nid, Lists.immutable.of(Shared.GSRS_UUID.concept(namespace), substance.uuid().toString()));
        if (substance.unii().isPresent()) {
            writer.semantic(stamp, PublicIds.of(UuidT5Generator.get(uuid, "unii")), KernelPattern.IDENTIFIER_PATTERN,
                    nid, Lists.immutable.of(Shared.UNII.concept(namespace), substance.unii().get()));
            uniiIdentifiers++;
        }
        for (Substance.Code code : substance.identifierCodes()) {
            writer.semantic(stamp, PublicIds.of(UuidT5Generator.get(uuid, "code|" + code.uuid())),
                    KernelPattern.IDENTIFIER_PATTERN, nid, Lists.immutable.of(codeSystem(code.system()), code.code()));
            codesBySystem.merge(code.system(), 1L, Long::sum);
        }
        substance.codesLeftOut().forEach((reason, count) -> codesLeftOut.merge(reason, count, Long::sum));
        List<Substance.Name> codeNames = substance.codeNameIdentifiers();
        for (Substance.Name codeName : codeNames) {
            writer.semantic(stamp, PublicIds.of(UuidT5Generator.get(uuid, "code name|" + codeName.uuid())),
                    KernelPattern.IDENTIFIER_PATTERN, nid,
                    Lists.immutable.of(Shared.CODE_NAME.concept(namespace), codeName.name()));
        }
        codeNameIdentifiers += codeNames.size();
        codeNameRepeats += codes - codeNames.size();
        substance.structure().ifPresent(structure -> {
            writer.semantic(stamp, PublicIds.of(UuidT5Generator.get(uuid, "structure")), chemicalStructure, nid,
                    Lists.immutable.of(structure.smiles(), structure.formula(), structure.charge(),
                            structure.molecularWeight(), structure.stereochemistry(), structure.opticalActivity()));
            structures++;
        });
        for (Substance.Relationship relationship : substance.relationships()) {
            relationship.leftOut().ifPresentOrElse(
                    reason -> relationshipsLeftOut.merge(reason, 1L, Long::sum),
                    () -> pendingRelationships.add(new PendingRelationship(uuid, nid, relationship)));
        }
        substancesWritten.add(substance.uuid());
        writer.statedParent(stamp, PublicIds.of(uuid), PublicIds.of(substanceClass.uuid(namespace)));
        byClass.merge(substance.substanceClass(), 1L, Long::sum);
        if (!substance.named()) {
            unnamed++;
        }
        if (++substances % 10_000 == 0) {
            LOG.info("substances: {}", substances);
        }
    }

    /**
     * Writes the relationships held since each substance was written: each one whose related
     * substance was written too; the rest are counted. Call once, after every substance.
     */
    void relationships() {
        for (PendingRelationship pending : pendingRelationships) {
            Substance.Relationship relationship = pending.relationship();
            if (!substancesWritten.contains(relationship.related())) {
                relationshipsLeftOut.merge("related substance not written", 1L, Long::sum);
                continue;
            }
            UUID relatedUuid = GsrsTerms.substanceUuid(namespace, relationship.related());
            writer.semantic(stamp, PublicIds.of(UuidT5Generator.get(pending.substanceUuid(),
                            "relationship|" + relationship.uuid())), substanceRelationship, pending.substanceNid(),
                    Lists.immutable.of(relationshipType(relationship.type()),
                            EntityProxy.Concept.make(PublicIds.of(relatedUuid))));
            relationships++;
        }
        pendingRelationships.clear();
    }

    /**
     * A relationship type's concept, written before its first relationship, under Substance
     * relationship type.
     */
    private ConceptFacade relationshipType(String type) {
        return relationshipTypes.computeIfAbsent(type, name -> {
            UUID uuid = GsrsTerms.relationshipTypeUuid(namespace, name);
            long nid = writer.concept(stamp, PublicIds.of(uuid));
            describe(nid, uuid, name + " (GSRS relationship type)", name);
            writer.statedParent(stamp, PublicIds.of(uuid), PublicIds.of(Shared.RELATIONSHIP_TYPE.uuid(namespace)));
            return EntityProxy.Concept.make(name + " (GSRS relationship type)", PublicIds.of(uuid));
        });
    }

    /**
     * A code system's identifier source, written before its first code: the source another
     * knowledge base defines, if it is a {@link KnownSource}, else one of GSRS's own.
     */
    private ConceptFacade codeSystem(String system) {
        return codeSystems.computeIfAbsent(system, name -> KnownSource.ofCodeSystem(name)
                .map(this::knownSource)
                .orElseGet(() -> {
                    UUID uuid = GsrsTerms.codeSystemUuid(namespace, name);
                    long nid = writer.concept(stamp, PublicIds.of(uuid));
                    describe(nid, uuid, name + " (GSRS)", name);
                    writer.statedParent(stamp, PublicIds.of(uuid), KernelConcept.IDENTIFIER_SOURCE.publicId());
                    return EntityProxy.Concept.make(name + " (GSRS)", PublicIds.of(uuid));
                }));
    }

    /**
     * A source another knowledge base defines, written as it is there: its identity, and its names
     * under their identities there, so a store holding both names it once. Stated under Identifier
     * Source in GSRS's own axiom, which leaves the other knowledge base's axiom as it is.
     */
    private ConceptFacade knownSource(KnownSource source) {
        long nid = writer.concept(stamp, PublicIds.of(source.uuid()));
        writer.describe(stamp, nid, source.fullyQualifiedNameUuid(), source.fullyQualifiedName(),
                KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE);
        writer.describe(stamp, nid, source.regularNameUuid(), source.regularName(),
                KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE);
        writer.statedParent(stamp, PublicIds.of(source.uuid()), KernelConcept.IDENTIFIER_SOURCE.publicId());
        return EntityProxy.Concept.make(source.fullyQualifiedName(), PublicIds.of(source.uuid()));
    }

    private void describe(long nid, UUID uuid, String fullyQualifiedName, String regularName) {
        writer.describe(stamp, nid, UuidT5Generator.get(uuid, "fqn"), fullyQualifiedName,
                KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE);
        writer.describe(stamp, nid, UuidT5Generator.get(uuid, "name"), regularName,
                KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE);
    }
}
