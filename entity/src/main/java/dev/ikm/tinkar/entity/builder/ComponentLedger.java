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
package dev.ikm.tinkar.entity.builder;

import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import dev.ikm.tinkar.terms.PatternFacade;
import dev.ikm.tinkar.common.id.LongIdList;
import dev.ikm.tinkar.common.id.LongIdSet;
import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.common.id.PublicIdList;
import dev.ikm.tinkar.common.id.PublicIdSet;
import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.util.uuid.UuidT5Generator;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.PublicIdentifierRecord;
import dev.ikm.tinkar.entity.RecordListBuilder;
import dev.ikm.tinkar.entity.SemanticRecord;
import dev.ikm.tinkar.entity.SemanticRecordBuilder;
import dev.ikm.tinkar.entity.SemanticVersionRecord;
import dev.ikm.tinkar.entity.SemanticVersionRecordBuilder;
import dev.ikm.tinkar.entity.Entity;
import dev.ikm.tinkar.entity.StampRecord;
import dev.ikm.tinkar.entity.StampVersionRecord;
import dev.ikm.tinkar.entity.graph.DiGraphEntity;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpressionBuilder;
import dev.ikm.tinkar.terms.ConceptFacade;
import dev.ikm.tinkar.terms.EntityFacade;
import org.eclipse.collections.api.factory.Lists;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The shared ledger state and replay machinery behind {@link ConceptBuilder} and
 * {@link PatternBuilder}: birth bookkeeping, chronological-scope enforcement, the
 * description ledgers (with their US-dialect acceptability semantics), and the
 * stamp/description writes. Package-private — the builders are the API.
 */
final class ComponentLedger {

    final PublicId componentId;
    /**
     * The component's least UUID ({@link PublicId#leastUuid()}) — the T5 namespace for
     * attached-semantic derivation. The least, so a derived identity depends on the component's
     * UUIDs and not on the order its public id lists them.
     */
    final UUID componentUuid;
    final String birthFqn;

    /**
     * The language seed of every derived description identity: {@code T5(component,
     * kind|seed|ordinal)}. A permanent literal, English language's least UUID, which is the first
     * UUID {@code KernelConcept.ENGLISH_LANGUAGE} carried when the derivation was defined (a proxy
     * made from UUIDs keeps them sorted), and never read from a proxy again: a derived identity
     * must not move with how some binding lists a component's UUIDs.
     */
    private static final UUID DESCRIPTION_LANGUAGE_SEED = UUID.fromString("02018e5a-46ba-5297-92f1-6931b9f98a12");
    /** The component's name in each binding class it is bound in, in binding order. */
    final Map<BindingClass, String> bindings = new LinkedHashMap<>();

    final List<Stamp> componentStamps = new ArrayList<>();
    final List<DescriptionLedger> descriptions = new ArrayList<>();
    /** The generic declared-identity semantic ledgers, in the order they were opened. */
    private final List<GenericSemanticLedger> genericSemantics = new ArrayList<>();
    /**
     * Every UUID of every generic semantic's declared identity, to its ledger: a declaration
     * naming any of a semantic's UUIDs finds that semantic.
     */
    private final Map<UUID, GenericSemanticLedger> genericSemanticsByUuid = new HashMap<>();
    private final List<VersionEntry<Consumer<LogicalExpressionBuilder>>> axiomVersions = new ArrayList<>();
    private final Set<UUID> writtenStamps = new HashSet<>();
    private final SessionRegistry registry;

    private PublicId declaredAxiomIdentity;
    private ActiveStamp birthStamp;
    private boolean fqnDeclaredExplicitly = false;
    private boolean fqnSeeded = false;
    private long lastStampTime = Long.MIN_VALUE;
    private boolean born = false;
    /** Whether the component adopts an identity established elsewhere rather than deriving one. */
    private final boolean identityDeclared;
    /**
     * Whether the opening scope was a retirement scope on an established component
     * (IKE-Network/ike-issues#1130): the ledger retires what the base holds and seeds
     * nothing of its own.
     */
    private boolean bornRetired = false;

    ComponentLedger(PublicId componentId, String birthFqn, SessionRegistry registry, boolean identityDeclared) {
        this.componentId = componentId;
        this.componentUuid = componentId.leastUuid();
        this.birthFqn = birthFqn;
        this.registry = registry;
        this.identityDeclared = identityDeclared;
    }

    /**
     * Binds the component in a binding class under a constant name.
     *
     * @throws IllegalArgumentException if the name is not a Java identifier
     * @throws IllegalStateException    if the component is bound in the class under another name
     */
    void bind(BindingClass bindingClass, String constant) {
        if (!BindingClass.isJavaIdentifier(constant)) {
            throw new IllegalArgumentException("A binding must be a Java identifier: \"" + constant
                    + "\" for " + birthFqn);
        }
        String prior = bindings.putIfAbsent(bindingClass, constant);
        if (prior != null && !prior.equals(constant)) {
            throw new IllegalStateException(birthFqn + " is bound in " + bindingClass.name() + " as " + prior
                    + "; a component has one name in a binding class, not also " + constant);
        }
    }

    boolean born() {
        return born;
    }

    boolean bornRetired() {
        return bornRetired;
    }

    /**
     * Records the birth scope: the component's first version, and the birth stamp for
     * the deferred fully-qualified-name seeding (see {@link #seedFqnIfImplicit()}).
     * Idempotent guard is the caller's {@code born()} check.
     */
    void birth(ActiveStamp stamp) {
        born = true;
        birthStamp = stamp;
        componentStamps.add(stamp);
    }

    /**
     * Records the opening scope of a component this ledger did not declare: a retirement
     * scope on an identity established elsewhere (IKE-Network/ike-issues#1130). The
     * ledger adopts the identity and retires what the base holds without restating it.
     * No version is recorded here: the scope's {@code retire()} records the component's
     * own inactive version, and a scope that names only semantics leaves the component
     * as the base has it. Nothing is seeded for such a component; its descriptions stay
     * with the base.
     *
     * @throws IllegalStateException if the component's identity is derived: a component
     *                               this ledger would have created has nothing
     *                               established to retire
     */
    void birthRetired() {
        if (!identityDeclared) {
            throw new IllegalStateException(
                    "Cannot open a retirement scope before the birth scope: " + birthFqn
                            + " — only a component whose identity is established elsewhere can be"
                            + " retired without one; declare that identity with concept(fqn, uuid)");
        }
        born = true;
        bornRetired = true;
    }

    /**
     * Seeds the derived-identity fully-qualified-name description — and its US-dialect
     * acceptability — at the birth stamp, unless the ledger declared its fully qualified
     * name explicitly as a generic declared-identity semantic. The auto-seed is an
     * authoring convenience default; ingested content carries its FQN description's
     * established identity, and seeding a derived twin would break identity-exact round
     * trip. Another description declared that way — a keyword spelling, a synonym with
     * an established identity — leaves the seed in place: a component without a fully
     * qualified name cannot be declared at all. Idempotent; runs on demand (write, or the first
     * FQN-referencing verb). A component opened by a retirement scope seeds nothing
     * either: its descriptions are the base's (IKE-Network/ike-issues#1130).
     */
    private void seedFqnIfImplicit() {
        if (fqnSeeded || fqnDeclaredExplicitly || bornRetired) {
            return;
        }
        fqnSeeded = true;
        DescriptionLedger fqn = new DescriptionLedger(
                UuidT5Generator.get(componentUuid,
                        "fully-qualified-name|" + DESCRIPTION_LANGUAGE_SEED),
                KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE, KernelConcept.ENGLISH_LANGUAGE);
        fqn.versions.add(new VersionEntry<>(birthStamp, birthFqn));
        fqn.dialects.add(new VersionEntry<>(birthStamp, KernelConcept.PREFERRED));
        descriptions.add(0, fqn);
    }

    void checkChronology(Stamp stamp) {
        registry.requireStampAgreement(stamp);
        if (stamp.time() < lastStampTime) {
            throw new IllegalArgumentException(
                    "Ledger scopes must be chronological: stamp time " + stamp.time()
                            + " precedes prior scope time " + lastStampTime + " for " + birthFqn);
        }
        lastStampTime = stamp.time();
    }

    void requireBornForRetirement() {
        if (!born) {
            throw new IllegalStateException(
                    "Cannot open a retirement scope before the birth scope: " + birthFqn);
        }
    }

    void requireBornForWrite() {
        if (!born) {
            throw new IllegalStateException("A declaration requires a birth scope before write: " + birthFqn);
        }
    }

    /**
     * Adds a new description of the given type; identity is derived from the authoring
     * context: {@code T5(component, kindKey|language|ordinal)}, where the ordinal is the
     * count of same-type descriptions already declared — stable because the ledger is
     * append-only.
     */
    void addDescription(ConceptFacade type, String kindKey, String text, Stamp stamp) {
        long ordinal = descriptions.stream().filter(d -> EntityFacade.same(d.type, type)).count();
        UUID descriptionUuid = UuidT5Generator.get(componentUuid,
                kindKey + "|" + DESCRIPTION_LANGUAGE_SEED + "|" + ordinal);
        DescriptionLedger description = new DescriptionLedger(descriptionUuid, type, KernelConcept.ENGLISH_LANGUAGE);
        description.versions.add(new VersionEntry<>(stamp, text));
        description.dialects.add(new VersionEntry<>(stamp, KernelConcept.PREFERRED));
        descriptions.add(description);
    }

    /**
     * Resolves the single live description of the given type carrying the given current
     * text — the reference mechanism for revise/retire verbs.
     */
    DescriptionLedger resolveLive(ConceptFacade type, String currentText, String kindLabel) {
        List<DescriptionLedger> matches = descriptions.stream()
                .filter(d -> EntityFacade.same(d.type, type))
                .filter(d -> !d.retired())
                .filter(d -> d.currentText().equals(currentText))
                .toList();
        if (matches.isEmpty()) {
            throw new IllegalArgumentException(
                    "No live " + kindLabel + " with text \"" + currentText + "\" on " + birthFqn);
        }
        if (matches.size() > 1) {
            throw new IllegalArgumentException(
                    "Ambiguous reference: " + matches.size() + " live " + kindLabel + "s with text \""
                            + currentText + "\" on " + birthFqn);
        }
        return matches.getFirst();
    }

    /** The fully qualified name's ledger — seeded on demand, always the first description. */
    DescriptionLedger fqnLedger() {
        if (bornRetired) {
            throw new IllegalStateException(
                    "The descriptions of " + birthFqn + " are the base's — a component opened by a"
                            + " retirement scope carries no ledger fully qualified name to revise");
        }
        if (fqnDeclaredExplicitly) {
            throw new IllegalStateException(
                    "The fully qualified name of " + birthFqn + " is declared explicitly with its"
                            + " established identity — revise it by restating that generic"
                            + " semantic, not with reviseFullyQualifiedName");
        }
        seedFqnIfImplicit();
        return descriptions.getFirst();
    }

    /**
     * Records a new version of the component itself at the given stamp — birth,
     * revision, or retirement. One version per stamp: the store merge keys versions by
     * stamp, so a second component version at one stamp would silently collapse.
     */
    void addComponentStamp(Stamp stamp) {
        requireNewStamp(componentStamps, stamp, "the component chronology");
        componentStamps.add(stamp);
    }

    /**
     * Appends a version to a description ledger under the one-version-per-stamp guard —
     * the funnel for every revise and retire description verb.
     */
    void appendDescriptionVersion(DescriptionLedger description, Stamp stamp, String text) {
        requireNewStamp(description.versions.stream().map(VersionEntry::stamp).toList(), stamp,
                "description \"" + description.currentText() + "\"");
        description.versions.add(new VersionEntry<>(stamp, text));
    }

    /**
     * One version per stamp per ledger: rejects a stamp whose identity overlaps — by any
     * UUID, matching the store's merge-by-any-UUID identity — a stamp already carrying a
     * version in the same ledger. The store merge keys versions by stamp nid and lets
     * the newest payload silently replace an earlier one; this guard makes that a
     * compose-time error instead.
     */
    void requireNewStamp(Iterable<Stamp> stampsInUse, Stamp stamp, String what) {
        for (Stamp used : stampsInUse) {
            if (PublicId.equals(used.publicId(), stamp.publicId())) {
                throw new IllegalArgumentException(
                        what + " of " + birthFqn + " already has a version at stamp "
                                + stamp.publicId().idString() + " — the store keys versions by"
                                + " stamp, so a second payload would silently replace the first");
            }
        }
    }

    /** The current text of the first live definition description, if any. */
    java.util.Optional<String> currentDefinition() {
        return descriptions.stream()
                .filter(d -> EntityFacade.same(d.type, KernelConcept.DEFINITION_DESCRIPTION_TYPE))
                .filter(d -> !d.retired())
                .findFirst()
                .map(DescriptionLedger::currentText);
    }

    // ------------------------------------------------------------ generic semantics

    /**
     * Appends a version to a generic declared-identity semantic — creating its ledger on
     * first use, resuming it on later ones. The semantic references this ledger's
     * component when {@code referencedComponent} is null, or the given established
     * identity otherwise (a dialect on a declared-identity description, for example).
     * Resume must agree on identity, pattern, and referenced component; and a semantic
     * takes at most one version per stamp — the store merge keys versions by stamp, so
     * a second payload under the same stamp would silently replace the first.
     * <p>
     * An explicit declaration of the fully-qualified-name description (a
     * description-pattern semantic whose type field is the FQN type) suppresses the
     * derived-identity FQN auto-seed — ingested content carries its FQN description's
     * established identity.
     */
    void addGenericVersion(PatternFacade pattern, PublicId declaredIdentity,
                           PublicId referencedComponent, Stamp stamp, Object[] fieldValues) {
        if (pattern == null) {
            throw new IllegalArgumentException("A generic semantic requires its pattern: " + birthFqn);
        }
        requireDeclaredIdentity(declaredIdentity);
        // A reference to the component's own identity is a self-reference, whichever of
        // its UUIDs named it — normalize so the suppression gate and agreement see it.
        if (referencedComponent != null && PublicId.equals(referencedComponent, componentId)) {
            referencedComponent = null;
        }
        // All validation precedes any mutation: a rejected declaration must leave the
        // session exactly as it was, or a caught rejection corrupts a later write().
        boolean explicitFqn = referencedComponent == null && isExplicitFqnDeclaration(pattern, fieldValues);
        if (explicitFqn && fqnSeeded) {
            throw new IllegalStateException(
                    "The derived-identity fully qualified name of " + birthFqn + " was already"
                            + " seeded — declare established descriptions before any FQN-referencing"
                            + " verb or mid-ledger write");
        }
        List<Object> values = validateFieldValues(fieldValues);
        GenericSemanticLedger semantic = openGenericSemantic(pattern, declaredIdentity, referencedComponent);
        requireNewStamp(semantic.versions.stream().map(VersionEntry::stamp).toList(), stamp,
                "semantic " + semantic.semanticId);
        semantic.versions.add(new VersionEntry<>(stamp, values));
        if (explicitFqn) {
            fqnDeclaredExplicitly = true;
        }
    }

    /**
     * Appends a retirement version to a generic declared-identity semantic: the same
     * fields under an inactive stamp when {@code fieldValues} is empty (a pure status
     * change), or the given payload verbatim — retired versions carry field values too.
     * <p>
     * On a component opened by a retirement scope, an identity this ledger never declared
     * names a semantic the base holds (IKE-Network/ike-issues#1130): the ledger opens it
     * and the retired version carries exactly the given payload, none for a membership.
     * On a born component the identity must have been declared, so a mistyped identity
     * still fails at compose time.
     */
    void retireGenericVersion(PatternFacade pattern, PublicId declaredIdentity,
                              InactiveStamp stamp, Object[] fieldValues) {
        requireDeclaredIdentity(declaredIdentity);
        GenericSemanticLedger semantic = genericSemantic(declaredIdentity);
        List<Object> values;
        if (semantic == null) {
            if (!bornRetired) {
                throw new IllegalArgumentException(
                        "No semantic with declared identity " + declaredIdentity + " on " + birthFqn
                                + " to retire — retirement follows declaration");
            }
            if (pattern == null) {
                throw new IllegalArgumentException("A generic semantic requires its pattern: " + birthFqn);
            }
            values = validateFieldValues(fieldValues);
            semantic = openGenericSemantic(pattern, declaredIdentity, null);
        } else {
            requireSemanticIdentityAgreement(semantic, declaredIdentity);
            requirePatternAgreement(semantic, pattern);
            values = fieldValues.length == 0
                    ? semantic.versions.getLast().value()
                    : validateFieldValues(fieldValues);
        }
        requireNewStamp(semantic.versions.stream().map(VersionEntry::stamp).toList(), stamp,
                "semantic " + semantic.semanticId);
        semantic.versions.add(new VersionEntry<>(stamp, values));
    }

    private GenericSemanticLedger openGenericSemantic(PatternFacade pattern, PublicId declaredIdentity,
                                                      PublicId referencedComponent) {
        GenericSemanticLedger opened = genericSemantic(declaredIdentity);
        if (opened == null) {
            registry.registerIdentity(declaredIdentity,
                    "semantic " + declaredIdentity.idString() + " on \"" + birthFqn + "\"");
            GenericSemanticLedger created =
                    new GenericSemanticLedger(declaredIdentity, pattern, referencedComponent);
            genericSemantics.add(created);
            for (UUID uuid : declaredIdentity.asUuidArray()) {
                genericSemanticsByUuid.put(uuid, created);
            }
            return created;
        }
        requireSemanticIdentityAgreement(opened, declaredIdentity);
        requirePatternAgreement(opened, pattern);
        boolean sameReference = opened.referencedComponent == null
                ? referencedComponent == null
                : referencedComponent != null
                        && PublicId.equals(opened.referencedComponent, referencedComponent);
        if (!sameReference) {
            throw new IllegalArgumentException(
                    "Semantic " + declaredIdentity + " on " + birthFqn
                            + " is already opened with a different referenced component");
        }
        return opened;
    }

    /** The generic semantic ledger a declared identity names by any of its UUIDs, or null. */
    private GenericSemanticLedger genericSemantic(PublicId declaredIdentity) {
        for (UUID uuid : declaredIdentity.asUuidArray()) {
            GenericSemanticLedger semantic = genericSemanticsByUuid.get(uuid);
            if (semantic != null) {
                return semantic;
            }
        }
        return null;
    }

    private void requireSemanticIdentityAgreement(GenericSemanticLedger semantic, PublicId declaredIdentity) {
        if (!sameUuids(semantic.semanticId, declaredIdentity)) {
            throw new IllegalArgumentException(
                    "Semantic " + declaredIdentity + " on " + birthFqn + " is already opened with"
                            + " identity " + semantic.semanticId + " — declared identities must agree exactly");
        }
    }

    private void requirePatternAgreement(GenericSemanticLedger semantic, PatternFacade pattern) {
        if (pattern == null || !PublicId.equals(semantic.pattern.publicId(), pattern.publicId())) {
            throw new IllegalArgumentException(
                    "Semantic " + semantic.semanticId + " on " + birthFqn + " belongs to pattern "
                            + semantic.pattern.description() + " — patterns must agree on resume");
        }
    }

    private void requireDeclaredIdentity(PublicId declaredIdentity) {
        if (declaredIdentity == null || declaredIdentity.uuidCount() == 0) {
            throw new IllegalArgumentException(
                    "A generic semantic requires the declared identity it adopts, with at least one UUID: "
                            + birthFqn);
        }
    }

    /**
     * Validates that every field value is compose-safe: a value type the store accepts,
     * carried in identity form — never nids — so replay into a fresh store resolves the
     * references itself. DiTree- and DiGraph-typed values are carried as
     * {@link GraphFieldValue} specs and materialized at write; object arrays carry their
     * elements, each validated by the same scalar/identity rules (nesting arrays or
     * graphs inside an array is rejected — IKE-Network/ike-issues#885). Field-count and
     * datatype fit against the pattern's field definitions belong to the release
     * verifier: at compose time the pattern chronology need not be present at all.
     */
    private List<Object> validateFieldValues(Object[] fieldValues) {
        List<Object> values = new ArrayList<>(fieldValues.length);
        for (int index = 0; index < fieldValues.length; index++) {
            Object value = fieldValues[index];
            validateFieldValue(index, value, false);
            values.add(value);
        }
        return List.copyOf(values);
    }

    /**
     * Validates one field value — or, inside an object array, one element — against the
     * compose-safe rules of {@link #validateFieldValues(Object[])}.
     *
     * @param index          the field's position, for the error message
     * @param value          the value to validate
     * @param insideArray    whether the value is an object-array element, which excludes
     *                       nested arrays and graph specs
     */
    private void validateFieldValue(int index, Object value, boolean insideArray) {
        if (value == null) {
            throw new IllegalArgumentException(
                    "Field " + index + " on " + birthFqn + " is null — the store rejects null field values");
        }
        if (value instanceof Double) {
            throw new IllegalArgumentException(
                    "Field " + index + " on " + birthFqn + " is a double — the store narrows double"
                            + " to float silently; pass a Float");
        }
        if (value instanceof LongIdList || value instanceof LongIdSet) {
            throw new IllegalArgumentException(
                    "Field " + index + " on " + birthFqn + " is nid-based and not replay-stable —"
                            + " pass a PublicIdList or PublicIdSet");
        }
        if (value instanceof DiTreeEntity || value instanceof DiGraphEntity) {
            throw new IllegalArgumentException(
                    "Field " + index + " on " + birthFqn + " is a nid-based graph and not"
                            + " replay-stable — pass a GraphFieldValue.Tree or GraphFieldValue.Graph"
                            + " (or state axiom semantics with statedAxioms), which defers graph"
                            + " construction to write");
        }
        if (value instanceof GraphFieldValue) {
            if (insideArray) {
                throw new IllegalArgumentException(
                        "Field " + index + " on " + birthFqn + " nests a graph value inside an object"
                                + " array — not supported");
            }
            return;
        }
        // byte[] is not an Object[] subtype, so byte-array fields never reach this branch.
        if (value instanceof Object[] elements) {
            if (insideArray) {
                throw new IllegalArgumentException(
                        "Field " + index + " on " + birthFqn + " nests an object array inside an object"
                                + " array — not supported");
            }
            for (Object element : elements) {
                validateFieldValue(index, element, true);
            }
            return;
        }
        boolean supported = value instanceof String || value instanceof Boolean
                || value instanceof Integer || value instanceof Long || value instanceof Float
                || value instanceof BigDecimal || value instanceof Instant || value instanceof byte[]
                || value instanceof EntityFacade || value instanceof PublicId
                || value instanceof PublicIdList || value instanceof PublicIdSet;
        if (!supported) {
            throw new IllegalArgumentException(
                    "Field " + index + " on " + birthFqn + " has unsupported type "
                            + value.getClass().getName() + " — supported: String, Boolean, Integer,"
                            + " Long, Float, BigDecimal, Instant, byte[], EntityFacade, PublicId,"
                            + " PublicIdList, PublicIdSet, Object[], GraphFieldValue.Tree,"
                            + " GraphFieldValue.Graph");
        }
    }

    /**
     * Whether a generic declaration is an explicit fully-qualified-name description of
     * this component: a well-formed description-pattern semantic whose type field — an
     * entity handle or a bare {@link PublicId} — is the FQN type. An explicit FQN means
     * the content arrives established (ingest), so the derived auto-seed must not add a
     * twin; any other description type leaves the seed in place.
     */
    private static boolean isExplicitFqnDeclaration(PatternFacade pattern, Object[] fieldValues) {
        if (!PublicId.equals(pattern.publicId(), KernelPattern.DESCRIPTION_PATTERN.publicId())
                || fieldValues.length != 4) {
            return false;
        }
        PublicId type = switch (fieldValues[3]) {
            case EntityFacade facade -> facade.publicId();
            case PublicId publicId -> publicId;
            case null, default -> null;
        };
        return type != null
                && PublicId.equals(type, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE.publicId());
    }

    /**
     * Whether two declared identities carry exactly the same UUIDs, in whatever order each lists
     * them — the agreement a restated declaration owes the first one ({@link PublicId#compareTo}
     * compares the sorted UUIDs whole).
     */
    private static boolean sameUuids(PublicId first, PublicId second) {
        return first.compareTo(second) == 0;
    }

    // ------------------------------------------------------------------ axioms

    /** Appends a stated-axiom version under the singleton semantic's derived identity. */
    void addAxiomVersion(Stamp stamp, Consumer<LogicalExpressionBuilder> axioms) {
        requireNewStamp(axiomVersions.stream().map(VersionEntry::stamp).toList(), stamp,
                "the stated-axiom semantic");
        axiomVersions.add(new VersionEntry<>(stamp, axioms));
    }

    /**
     * Appends a stated-axiom version under a declared identity — the identity the
     * stated-axiom semantic already carries in ingested or lifted content. The identity
     * must be declared at the semantic's first statement, and later statements must
     * agree (restating axioms plainly after a declared statement continues the same
     * semantic).
     */
    void addAxiomVersion(PublicId declaredIdentity, Stamp stamp, Consumer<LogicalExpressionBuilder> axioms) {
        if (declaredIdentity == null || declaredIdentity.uuidCount() == 0) {
            throw new IllegalArgumentException(
                    "A declared axiom identity requires a PublicId with at least one UUID: " + birthFqn);
        }
        if (declaredAxiomIdentity == null) {
            if (!axiomVersions.isEmpty()) {
                throw new IllegalArgumentException(
                        "The stated-axiom semantic of " + birthFqn + " is already versioned under its"
                                + " derived identity — declare the established identity at its first statement");
            }
            requireNewStamp(axiomVersions.stream().map(VersionEntry::stamp).toList(), stamp,
                    "the stated-axiom semantic");
            registry.registerIdentity(declaredIdentity,
                    "stated-axiom semantic of \"" + birthFqn + "\"");
            declaredAxiomIdentity = declaredIdentity;
        } else if (!sameUuids(declaredAxiomIdentity, declaredIdentity)) {
            throw new IllegalArgumentException(
                    "The stated-axiom semantic of " + birthFqn + " is declared with identity "
                            + declaredAxiomIdentity + " — cannot restate it with " + declaredIdentity);
        } else {
            requireNewStamp(axiomVersions.stream().map(VersionEntry::stamp).toList(), stamp,
                    "the stated-axiom semantic");
        }
        axiomVersions.add(new VersionEntry<>(stamp, axioms));
    }

    /**
     * Appends a stated-axiom retirement under the semantic's derived identity, or
     * continues the declared semantic when one was declared. A component opened by a
     * retirement scope has no derived axiom semantic to continue: the base's stated-axiom
     * semantic must be retired under its established identity
     * (IKE-Network/ike-issues#1130).
     *
     * @throws IllegalStateException if the component was opened by a retirement scope and
     *                               no axiom identity has been declared
     */
    void retireAxiomVersion(InactiveStamp stamp, Consumer<LogicalExpressionBuilder> axioms) {
        if (bornRetired && declaredAxiomIdentity == null) {
            throw new IllegalStateException(
                    "The stated-axiom semantic of " + birthFqn + " is the base's — retire it under"
                            + " its established identity: retireStatedAxioms(identity, axioms)");
        }
        addAxiomVersion(stamp, axioms);
    }

    // ------------------------------------------------------------------ replay

    /**
     * Writes an entity of this ledger's into the store and records it as written by the session,
     * for the closure gate over the set's own writes ({@link KnowledgeSet#writeLayer()}).
     *
     * @param entity the entity, holding only this ledger's versions
     */
    void put(Entity<?> entity) {
        EntityService.get().putEntity(entity);
        registry.recordWritten(entity);
    }

    /** The nid of this ledger's component as a concept, minted under the concept pattern if it is new. */
    long conceptNid() {
        return conceptNidFor(componentId);
    }

    /** The nid of this ledger's component as a pattern, minted under the pattern-of-patterns if it is new. */
    long patternNid() {
        return EntityService.get().nidForPattern(componentId);
    }

    /**
     * Writes the stamp entity for a declared stamp if this ledger has not written it
     * yet, and returns its nid. Stamp identity is tuple-derived — so re-writing the same
     * tuple is a no-op merge — or declared, when the stamp adopts an established
     * identity ({@link Stamp#declaredIdentity()}); a declared identity may carry
     * multiple UUIDs, all registered to the one nid.
     */
    long writeStamp(Stamp stamp) {
        registry.requireStampAgreement(stamp);
        PublicId stampId = stamp.publicId();
        long stampNid = EntityService.get().nidForStamp(stampId);
        boolean alreadyWritten = false;
        for (UUID uuid : stampId.asUuidArray()) {
            if (writtenStamps.contains(uuid)) {
                alreadyWritten = true;
                break;
            }
        }
        if (!alreadyWritten) {
            for (UUID uuid : stampId.asUuidArray()) {
                writtenStamps.add(uuid);
            }
            registry.recordWritten(putStampEntity(stamp, stampNid));
        }
        return stampNid;
    }

    /**
     * Writes the stamp entity for a declared stamp under its nid. Writing the same stamp
     * again merges to the same entity.
     */
    static StampRecord putStampEntity(Stamp stamp, long stampNid) {
        PublicIdentifierRecord stampIdRecord = PublicIdentifierRecord.make(stamp.publicId());
        RecordListBuilder<StampVersionRecord> versionRecords = RecordListBuilder.make();
        StampRecord stampEntity = new StampRecord(stampIdRecord.mostSignificantBits(),
                stampIdRecord.leastSignificantBits(), stampIdRecord.additionalUuidLongs(), stampNid,
                versionRecords);
        versionRecords.add(new StampVersionRecord(stampEntity, stamp.state().nid(), stamp.time(),
                conceptNidFor(stamp.author().publicId()), conceptNidFor(stamp.module().publicId()),
                conceptNidFor(stamp.path().publicId())));
        versionRecords.build();
        EntityService.get().putEntity(stampEntity);
        return stampEntity;
    }

    /** Writes every description ledger and its dialect-acceptability semantic. */
    void writeDescriptions(long componentNid) {
        seedFqnIfImplicit();
        for (DescriptionLedger description : descriptions) {
            writeDescription(description, componentNid);
        }
    }

    private void writeDescription(DescriptionLedger description, long componentNid) {
        RecordListBuilder<SemanticVersionRecord> versions = RecordListBuilder.make();
        SemanticRecord bootstrap = newSemantic(PublicIds.of(description.uuid),
                KernelPattern.DESCRIPTION_PATTERN, componentNid, versions);
        long descriptionNid = bootstrap.nid();
        for (VersionEntry<String> version : description.versions) {
            versions.add(SemanticVersionRecordBuilder.builder()
                    .chronology(bootstrap)
                    .stampNid(writeStamp(version.stamp()))
                    .fieldValues(Lists.immutable.of(
                            description.language, version.value(),
                            KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, description.type))
                    .build());
        }
        put(
                SemanticRecordBuilder.builder(bootstrap).versions(versions.toImmutable()).build());

        writeDialect(description, descriptionNid);
    }

    private void writeDialect(DescriptionLedger description, long descriptionNid) {
        UUID dialectUuid = UuidT5Generator.get(description.uuid, "us-dialect");
        RecordListBuilder<SemanticVersionRecord> versions = RecordListBuilder.make();
        SemanticRecord bootstrap = newSemantic(PublicIds.of(dialectUuid),
                KernelPattern.US_DIALECT_PATTERN, descriptionNid, versions);
        for (VersionEntry<ConceptFacade> dialect : description.dialects) {
            versions.add(SemanticVersionRecordBuilder.builder()
                    .chronology(bootstrap)
                    .stampNid(writeStamp(dialect.stamp()))
                    .fieldValues(Lists.immutable.of(dialect.value()))
                    .build());
        }
        put(
                SemanticRecordBuilder.builder(bootstrap).versions(versions.toImmutable()).build());
    }

    /**
     * Writes the singleton stated-axiom semantic: identity declared when the ledger
     * adopted one, else derived from the component. Each version's {@link DiTreeEntity}
     * is composed here, at write — graph construction mints nids, so deferring it keeps
     * ledger composition store-free. Vertex UUIDs are minted deterministically from the
     * axiom identity and the version's stamp, in composition order: replaying the same
     * ledger reproduces the same graph bytes, which the store merge then no-ops instead
     * of silently replacing the version payload.
     */
    void writeAxioms(long componentNid) {
        if (axiomVersions.isEmpty()) {
            return;
        }
        PublicId axiomId = declaredAxiomIdentity != null
                ? declaredAxiomIdentity
                : PublicIds.of(UuidT5Generator.get(componentUuid, "el-plus-plus-stated-axioms"));
        RecordListBuilder<SemanticVersionRecord> versions = RecordListBuilder.make();
        SemanticRecord bootstrap = newSemantic(axiomId,
                KernelPattern.EL_PLUS_PLUS_STATED_AXIOMS_PATTERN, componentNid, versions);
        for (VersionEntry<Consumer<LogicalExpressionBuilder>> axiom : axiomVersions) {
            // Vertex UUIDs are not minted here: the write path correlates each version with the
            // ones before it and derives its newborns (IKE-Network/ike-issues#1310).
            LogicalExpressionBuilder logicalExpressionBuilder = new LogicalExpressionBuilder();
            axiom.value().accept(logicalExpressionBuilder);
            DiTreeEntity tree = (DiTreeEntity) logicalExpressionBuilder.build().sourceGraph();
            versions.add(SemanticVersionRecordBuilder.builder()
                    .chronology(bootstrap)
                    .stampNid(writeStamp(axiom.stamp()))
                    .fieldValues(Lists.immutable.of(tree))
                    .build());
        }
        put(
                SemanticRecordBuilder.builder(bootstrap).versions(versions.toImmutable()).build());
    }

    /**
     * Mints the nid of every generic semantic this ledger declares, under its pattern, before
     * any is written: a declaration elsewhere in the set may reference one
     * (IKE-Network/ike-issues#1313).
     */
    void registerSemanticNids() {
        for (GenericSemanticLedger semantic : genericSemantics) {
            if (semantic.semanticId != null) {
                EntityService.get().nidForSemantic(semantic.pattern.publicId(), semantic.semanticId);
            }
        }
    }

    /**
     * Writes every generic declared-identity semantic ledger. References are resolved to
     * nids here, at write: the referenced component and the pattern are minted from
     * their full public ids, so lookups by any of their UUIDs resolve — whether or not
     * their chronologies are present yet. {@link GraphFieldValue} specs materialize to
     * their nid-based graph entities here too, for the same reason
     * (IKE-Network/ike-issues#885).
     */
    void writeGenericSemantics(long componentNid) {
        for (GenericSemanticLedger semantic : genericSemantics) {
            long referencedNid = semantic.referencedComponent == null
                    ? componentNid
                    : referencedNidFor(semantic.referencedComponent);
            RecordListBuilder<SemanticVersionRecord> versions = RecordListBuilder.make();
            SemanticRecord bootstrap = newSemantic(semantic.semanticId,
                    semantic.pattern, referencedNid, versions);
            for (VersionEntry<List<Object>> version : semantic.versions) {
                List<Object> materialized = new ArrayList<>(version.value().size());
                for (Object value : version.value()) {
                    materialized.add(materializeFieldValue(value));
                }
                versions.add(SemanticVersionRecordBuilder.builder()
                        .chronology(bootstrap)
                        .stampNid(writeStamp(version.stamp()))
                        .fieldValues(Lists.immutable.ofAll(materialized))
                        .build());
            }
            put(
                    SemanticRecordBuilder.builder(bootstrap).versions(versions.toImmutable()).build());
        }
    }

    /**
     * Materializes one compose-form field value into its store form: a
     * {@link GraphFieldValue} spec becomes its nid-based graph entity; every other value
     * is already store-ready and passes through unchanged.
     *
     * @param value the compose-form value
     * @return the store-form value
     */
    private static Object materializeFieldValue(Object value) {
        return switch (value) {
            case GraphFieldValue.Tree tree -> tree.toDiTreeEntity();
            case GraphFieldValue.Graph graph -> graph.toDiGraphEntity();
            default -> value;
        };
    }

    /**
     * The nid of a concept, minted under the concept pattern if the store does not know it: a
     * store that keys nids by pattern refuses a mint with no pattern in scope, where a
     * sequential store minted any UUID (IKE-Network/ike-issues#1313).
     */
    static long conceptNidFor(PublicId publicId) {
        return EntityService.get().nidForConcept(publicId);
    }

    /**
     * The nid of a component a semantic references, which the store must know: every component
     * the set declares is registered under its own pattern before any is written
     * ({@link KnowledgeSet#write()}), and an established one is in the store. A public id
     * carries no kind, so a nid minted for one the store does not know would guess it
     * (IKE-Network/ike-issues#1313).
     *
     * @throws IllegalStateException if the store does not know the public id
     */
    static long referencedNidFor(PublicId publicId) {
        if (PrimitiveData.get().hasPublicId(publicId)) {
            return PrimitiveData.nid(publicId);
        }
        throw new IllegalStateException("A declaration references " + publicId.idString()
                + ", which neither the set declares nor the store holds: a public id carries no kind to mint"
                + " its nid under (IKE-Network/ike-issues#1313)");
    }

    /**
     * Builds a semantic bootstrap record from its full public id — additional UUIDs
     * included — minting the nid pattern-scoped from the pattern's public id the caller
     * already holds. Never reverse-resolves a nid to a public id, so it works on
     * persistent providers even when the pattern chronology is not present yet.
     */
    private static SemanticRecord newSemantic(PublicId semanticId, PatternFacade pattern,
                                              long referencedComponentNid,
                                              RecordListBuilder<SemanticVersionRecord> versions) {
        PublicIdentifierRecord identifier = PublicIdentifierRecord.make(semanticId);
        long nid = ScopedValue.where(PrimitiveData.SCOPED_PATTERN_PUBLICID_FOR_NID, pattern.publicId())
                .call(() -> PrimitiveData.nid(semanticId));
        return SemanticRecordBuilder.builder()
                .mostSignificantBits(identifier.mostSignificantBits())
                .leastSignificantBits(identifier.leastSignificantBits())
                .additionalUuidLongs(identifier.additionalUuidLongs())
                .nid(nid)
                .patternNid(EntityService.get().nidForPattern(pattern.publicId()))
                .referencedComponentNid(referencedComponentNid)
                .versions(versions)
                .build();
    }

    // ------------------------------------------------------------------ ledger records

    record VersionEntry<T>(Stamp stamp, T value) {
    }

    /**
     * The version ledger of one generic declared-identity semantic: its established
     * identity, its pattern, the component it references ({@code null} means the owning
     * component), and its versions in declaration order.
     */
    static final class GenericSemanticLedger {
        final PublicId semanticId;
        final PatternFacade pattern;
        final PublicId referencedComponent;
        final List<VersionEntry<List<Object>>> versions = new ArrayList<>();

        GenericSemanticLedger(PublicId semanticId, PatternFacade pattern, PublicId referencedComponent) {
            this.semanticId = semanticId;
            this.pattern = pattern;
            this.referencedComponent = referencedComponent;
        }
    }

    static final class DescriptionLedger {
        final UUID uuid;
        final ConceptFacade type;
        final ConceptFacade language;
        final List<VersionEntry<String>> versions = new ArrayList<>();
        final List<VersionEntry<ConceptFacade>> dialects = new ArrayList<>();

        DescriptionLedger(UUID uuid, ConceptFacade type, ConceptFacade language) {
            this.uuid = uuid;
            this.type = type;
            this.language = language;
        }

        String currentText() {
            return versions.getLast().value();
        }

        boolean retired() {
            return versions.getLast().stamp() instanceof InactiveStamp;
        }
    }
}
