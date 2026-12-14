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

import dev.ikm.tinkar.common.service.internal.EntityStore;
import dev.ikm.tinkar.common.id.LongIdCollection;
import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.util.uuid.UuidT5Generator;
import dev.ikm.tinkar.entity.Entity;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.FieldDefinitionForEntity;
import dev.ikm.tinkar.entity.PatternEntity;
import dev.ikm.tinkar.entity.PatternEntityVersion;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.StampEntity;
import dev.ikm.tinkar.entity.StampEntityVersion;
import dev.ikm.tinkar.entity.graph.DiGraphAbstract;
import dev.ikm.tinkar.entity.graph.EntityVertex;
import dev.ikm.tinkar.terms.ConceptFacade;
import dev.ikm.tinkar.terms.EntityFacade;
import dev.ikm.tinkar.terms.EntityProxy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A knowledge set: the identity root and ledger session of an authored content set — the
 * thing whose releases are change sets. The set's UUID acts as the RFC-4122 type-5
 * namespace for identity derivation: a concept's identity is
 * {@code T5(setUuid, fullyQualifiedNameAtBirth)}, so identity cannot be minted without a
 * meaningful name, and one UUID literal per knowledge set replaces one per concept.
 * Birth-FQN derivation is the seed for the formative declarations of every set; content
 * whose identity was established elsewhere — an existing starter set being ingested into
 * ledger form, or a concept minted interactively and lifted back into the source —
 * instead <em>declares</em> that identity alongside its FQN
 * ({@link #concept(String, UUID)}, {@link #pattern(String, UUID)} — or the
 * {@link #concept(String, PublicId)} / {@link #pattern(String, PublicId)} forms when the
 * established identity carries multiple UUIDs).
 *
 * <h2>The session registry — builders resume</h2>
 * A knowledge set keeps every builder it has opened, keyed by birth FQN:
 * {@link #concept(String)} and {@link #pattern(String)} return the <em>same</em> builder
 * on every call with the same FQN, so a ledger can pull a component back up at any point
 * — typically under a later stamp — and continue without restating anything. The source
 * therefore reads time-major, as a true ledger: declare a stamp inline, make the edits
 * under it across any components, declare the next stamp, continue. (Stamps need no
 * shared constants for this — stamp identity derives from the tuple, so restating the
 * same tuple anywhere is the same stamp.)
 * <p>
 * {@link #write()} replays the whole session into the open datastore. It is idempotent
 * and repeatable — all identities and stamps are derived, so re-writing merges to the
 * same state. Ledger composition is single-threaded by design.
 * <p>
 * The birth FQN is the identity seed <em>only</em>: the FQN description it creates may be
 * revised later without changing identity (the append-only ledger permanently records the
 * seed at its first declaration). Two rules keep the derivation safe, enforced by the
 * release verifier rather than this class: a birth FQN is never reused within a
 * knowledge set, even after retirement; and a released declaration's birth FQN is never
 * edited. Within one session, using the same FQN for both a concept and a pattern is an
 * error this class does reject — the identity would collide.
 */
public final class KnowledgeSet {

    private final UUID uuid;
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeSet.class);

    /**
     * System property that makes the referential-closure gate fatal
     * (IKE-Network/ike-issues#937). A self-contained set that must be closed sets it to
     * {@code true}; otherwise a closure violation is only logged, not thrown.
     */
    private static final String ENFORCE_CLOSURE_PROPERTY = "knowledgeSet.enforceClosure";

    private final Map<String, ConceptBuilder> concepts = new LinkedHashMap<>();
    private final Map<String, PatternBuilder> patterns = new LinkedHashMap<>();
    private final SessionRegistry registry = new SessionRegistry();
    private final List<Stamp> declaredStamps = new ArrayList<>();
    private final Map<String, BindingClass> bindingClasses = new LinkedHashMap<>();
    private final List<StampBinding> stampBindings = new ArrayList<>();
    private final Set<String> derivedReferencesIssued = new LinkedHashSet<>();

    private KnowledgeSet(UUID uuid) {
        this.uuid = uuid;
    }

    /**
     * Creates a knowledge set from its UUID literal.
     *
     * @param uuidString the set's UUID in canonical string form
     * @return the knowledge set
     * @throws IllegalArgumentException if {@code uuidString} is not a valid UUID
     */
    public static KnowledgeSet of(String uuidString) {
        return new KnowledgeSet(UUID.fromString(uuidString));
    }

    /**
     * The set's UUID — its single identity literal, and the type-5 namespace (RFC 4122
     * sense) from which every identity in the set derives.
     *
     * @return the set's UUID
     */
    public UUID uuid() {
        return uuid;
    }

    /**
     * Opens — or resumes — the concept declaration for the given birth FQN. The first
     * call creates the builder; every later call with the same FQN returns the same
     * builder, so the ledger continues rather than restates. The builder's first
     * {@link ConceptBuilder#at(ActiveStamp)} scope is the birth scope.
     *
     * @param fullyQualifiedName the concept's fully qualified name at birth — both the
     *                           identity seed and the FQN description's initial text
     * @return the (new or resumed) builder for the concept's version ledger
     * @throws IllegalArgumentException if {@code fullyQualifiedName} is null or blank,
     *                                  or already names a pattern in this knowledge set
     */
    public ConceptBuilder concept(String fullyQualifiedName) {
        return openConcept(fullyQualifiedName, null);
    }

    /**
     * Opens — or resumes — the concept declaration for the given birth FQN with a
     * <em>declared</em> identity: the concept's public id is the given UUID rather than
     * the {@code T5(setUuid, fqn)} derivation. Birth-FQN derivation remains the seed for
     * the formative declarations of every set; a declared identity adopts an identity
     * established elsewhere — content ingested from an existing starter set, or a concept
     * minted interactively (for example in Komet) and lifted back into the ledger. The
     * FQN is still the registry key and the FQN description's initial text, and is still
     * never reused within the set.
     * <p>
     * Resuming must agree on identity: once opened, a later call for the same FQN with a
     * different declared identity — or a declared identity where the derived one was
     * already opened, and vice versa when they differ — is rejected.
     *
     * @param fullyQualifiedName the concept's fully qualified name at birth
     * @param declaredIdentity   the established identity to adopt
     * @return the (new or resumed) builder for the concept's version ledger
     * @throws IllegalArgumentException if {@code fullyQualifiedName} is null or blank,
     *                                  already names a pattern in this knowledge set, or
     *                                  was already opened under a different identity;
     *                                  or if {@code declaredIdentity} is null
     */
    public ConceptBuilder concept(String fullyQualifiedName, UUID declaredIdentity) {
        if (declaredIdentity == null) {
            throw new IllegalArgumentException(
                    "A declared identity requires a UUID — use concept(fqn) for the derived identity");
        }
        return openConcept(fullyQualifiedName, PublicIds.of(declaredIdentity));
    }

    /**
     * Opens — or resumes — the concept declaration for the given birth FQN with a
     * <em>declared</em> identity carrying the full established {@link PublicId} — which
     * may hold multiple UUIDs, as store-established identities sometimes do. See
     * {@link #concept(String, UUID)} for the declared-identity semantics; this overload
     * exists because adoption must be identity-exact: an established id with two UUIDs
     * is adopted with both.
     *
     * @param fullyQualifiedName the concept's fully qualified name at birth
     * @param declaredIdentity   the established identity to adopt, in full
     * @return the (new or resumed) builder for the concept's version ledger
     * @throws IllegalArgumentException if {@code fullyQualifiedName} is null or blank,
     *                                  already names a pattern in this knowledge set, or
     *                                  was already opened under a different identity;
     *                                  or if {@code declaredIdentity} is null or empty
     */
    public ConceptBuilder concept(String fullyQualifiedName, PublicId declaredIdentity) {
        return openConcept(fullyQualifiedName, requireDeclared(declaredIdentity, "concept(fqn)"));
    }

    private ConceptBuilder openConcept(String fullyQualifiedName, PublicId declaredIdentity) {
        requireMeaningful(fullyQualifiedName, "concept");
        if (patterns.containsKey(fullyQualifiedName)) {
            throw new IllegalArgumentException(
                    "\"" + fullyQualifiedName + "\" already names a pattern in this knowledge set — identity would collide");
        }
        ConceptBuilder opened = concepts.get(fullyQualifiedName);
        if (opened != null) {
            requireIdentityAgreement(fullyQualifiedName, opened.publicId(), declaredIdentity);
            return opened;
        }
        PublicId identity =
                declaredIdentity != null ? declaredIdentity : PublicIds.of(uuidFor(fullyQualifiedName));
        requireReferenceFollowsDeclaration(fullyQualifiedName, declaredIdentity);
        registry.registerIdentity(identity, "concept \"" + fullyQualifiedName + "\"");
        ConceptBuilder created = new ConceptBuilder(identity, fullyQualifiedName, registry,
                declaredIdentity != null);
        concepts.put(fullyQualifiedName, created);
        return created;
    }

    /**
     * Opens — or resumes — the pattern declaration for the given birth FQN. The first
     * call creates the builder; every later call with the same FQN returns the same
     * builder. The builder's first {@link PatternBuilder#at(ActiveStamp)} scope is the
     * birth scope and must declare the pattern's meaning and purpose.
     *
     * @param fullyQualifiedName the pattern's fully qualified name at birth — both the
     *                           identity seed and the FQN description's initial text
     * @return the (new or resumed) builder for the pattern's version ledger
     * @throws IllegalArgumentException if {@code fullyQualifiedName} is null or blank,
     *                                  or already names a concept in this knowledge set
     */
    public PatternBuilder pattern(String fullyQualifiedName) {
        return openPattern(fullyQualifiedName, null);
    }

    /**
     * Opens — or resumes — the pattern declaration for the given birth FQN with a
     * <em>declared</em> identity: the pattern's public id is the given UUID rather than
     * the {@code T5(setUuid, fqn)} derivation. See {@link #concept(String, UUID)} for the
     * declared-identity semantics — adoption of an established identity (ingest or lift),
     * with the FQN still the registry key and never reused.
     *
     * @param fullyQualifiedName the pattern's fully qualified name at birth
     * @param declaredIdentity   the established identity to adopt
     * @return the (new or resumed) builder for the pattern's version ledger
     * @throws IllegalArgumentException if {@code fullyQualifiedName} is null or blank,
     *                                  already names a concept in this knowledge set, or
     *                                  was already opened under a different identity;
     *                                  or if {@code declaredIdentity} is null
     */
    public PatternBuilder pattern(String fullyQualifiedName, UUID declaredIdentity) {
        if (declaredIdentity == null) {
            throw new IllegalArgumentException(
                    "A declared identity requires a UUID — use pattern(fqn) for the derived identity");
        }
        return openPattern(fullyQualifiedName, PublicIds.of(declaredIdentity));
    }

    /**
     * Opens — or resumes — the pattern declaration for the given birth FQN with a
     * <em>declared</em> identity carrying the full established {@link PublicId} — which
     * may hold multiple UUIDs, as store-established identities sometimes do. See
     * {@link #concept(String, PublicId)}.
     *
     * @param fullyQualifiedName the pattern's fully qualified name at birth
     * @param declaredIdentity   the established identity to adopt, in full
     * @return the (new or resumed) builder for the pattern's version ledger
     * @throws IllegalArgumentException if {@code fullyQualifiedName} is null or blank,
     *                                  already names a concept in this knowledge set, or
     *                                  was already opened under a different identity;
     *                                  or if {@code declaredIdentity} is null or empty
     */
    public PatternBuilder pattern(String fullyQualifiedName, PublicId declaredIdentity) {
        return openPattern(fullyQualifiedName, requireDeclared(declaredIdentity, "pattern(fqn)"));
    }

    private PatternBuilder openPattern(String fullyQualifiedName, PublicId declaredIdentity) {
        requireMeaningful(fullyQualifiedName, "pattern");
        if (concepts.containsKey(fullyQualifiedName)) {
            throw new IllegalArgumentException(
                    "\"" + fullyQualifiedName + "\" already names a concept in this knowledge set — identity would collide");
        }
        PatternBuilder opened = patterns.get(fullyQualifiedName);
        if (opened != null) {
            requireIdentityAgreement(fullyQualifiedName, opened.publicId(), declaredIdentity);
            return opened;
        }
        PublicId identity =
                declaredIdentity != null ? declaredIdentity : PublicIds.of(uuidFor(fullyQualifiedName));
        requireReferenceFollowsDeclaration(fullyQualifiedName, declaredIdentity);
        registry.registerIdentity(identity, "pattern \"" + fullyQualifiedName + "\"");
        PatternBuilder created = new PatternBuilder(identity, fullyQualifiedName, registry,
                declaredIdentity != null);
        patterns.put(fullyQualifiedName, created);
        return created;
    }

    /**
     * Opens the default-value declaration for a pattern of this knowledge set
     * (IKE-Network/ike-issues#885): the sugar verb whose builder derives the semantic's
     * computed identity, fixes its attachment to the Default value concept, checks the
     * complete typed tuple against the pattern's declared field definitions at compose
     * time, and validates every scope's stamp against the Defaults and templates module
     * — see {@link FieldDefaultsBuilder}. The pattern must be declared in this knowledge
     * set; for a pattern declared elsewhere, use the generic semantic verb with the
     * computed identity (the write-path and release-verifier checks still apply there).
     *
     * @param patternFullyQualifiedName the pattern's fully qualified name at birth
     * @return the default-value builder for the pattern
     * @throws IllegalArgumentException if no pattern with that birth FQN is declared in
     *                                  this knowledge set
     */
    public FieldDefaultsBuilder fieldDefaults(String patternFullyQualifiedName) {
        return new FieldDefaultsBuilder(requireOpenPattern(patternFullyQualifiedName, "fieldDefaults"));
    }

    /**
     * Opens the template declaration for a (pattern, purpose) pair
     * (IKE-Network/ike-issues#885) — both keys required, because a purpose concept may
     * host templates of more than one pattern. The builder derives the computed
     * identity, fixes the attachment to the purpose concept, checks the complete typed
     * tuple, and validates the module gate — see {@link TemplateBuilder}. The pattern
     * must be declared in this knowledge set.
     *
     * @param patternFullyQualifiedName the pattern's fully qualified name at birth
     * @param purpose                   the purpose concept — typically minted with
     *                                  {@link #templatePurpose(String)}, or a concept
     *                                  whose identity was established elsewhere
     * @return the template builder for the pair
     * @throws IllegalArgumentException if no pattern with that birth FQN is declared in
     *                                  this knowledge set, or {@code purpose} is null
     */
    public TemplateBuilder template(String patternFullyQualifiedName, ConceptFacade purpose) {
        if (purpose == null) {
            throw new IllegalArgumentException(
                    "template requires the purpose concept — the (pattern, purpose) pair identifies a template");
        }
        return new TemplateBuilder(requireOpenPattern(patternFullyQualifiedName, "template"), purpose);
    }

    /**
     * Opens the template declaration for a (pattern, purpose) pair, the purpose resolved
     * by its birth FQN in this knowledge set — see
     * {@link #template(String, ConceptFacade)}. A purpose not yet opened resolves to the
     * derived identity, so a declared-identity purpose must be declared first (the same
     * rule as {@link #conceptRef(String)}).
     *
     * @param patternFullyQualifiedName the pattern's fully qualified name at birth
     * @param purposeFullyQualifiedName the purpose concept's fully qualified name at birth
     * @return the template builder for the pair
     * @throws IllegalArgumentException if no pattern with that birth FQN is declared in
     *                                  this knowledge set
     */
    public TemplateBuilder template(String patternFullyQualifiedName, String purposeFullyQualifiedName) {
        return template(patternFullyQualifiedName, conceptRef(purposeFullyQualifiedName));
    }

    /**
     * Opens — or resumes — a template purpose concept declaration
     * (IKE-Network/ike-issues#885): a concept minted as a child of the Template concept
     * by construction, its scopes validated against the Defaults and templates module —
     * see {@link TemplatePurposeBuilder}. Identity follows the ordinary birth-FQN
     * derivation; resuming the same FQN continues the same declaration.
     *
     * @param fullyQualifiedName the purpose concept's fully qualified name at birth
     * @return the template purpose builder
     * @throws IllegalArgumentException if {@code fullyQualifiedName} is null or blank,
     *                                  or already names a pattern in this knowledge set
     */
    public TemplatePurposeBuilder templatePurpose(String fullyQualifiedName) {
        return new TemplatePurposeBuilder(concept(fullyQualifiedName));
    }

    private PatternBuilder requireOpenPattern(String patternFullyQualifiedName, String verb) {
        PatternBuilder opened = patterns.get(patternFullyQualifiedName);
        if (opened == null) {
            throw new IllegalArgumentException(verb + " requires the pattern's declaration in this"
                    + " knowledge set — declare pattern(\"" + patternFullyQualifiedName + "\") first"
                    + " (compose-time shape conformance reads the declared field definitions); for a"
                    + " pattern declared elsewhere, use the generic semantic verb with the computed"
                    + " identity");
        }
        return opened;
    }

    /**
     * Declares a stamp the set carries whether or not any of its versions uses it, such as
     * the non-existent stamp ({@link Stamp#nonExistent()}) every store needs. The stamp is
     * written with the set ({@link #write()}), so a store loaded from the set's export holds
     * it. Declaring the same stamp again is a no-op; declaring another tuple under the same
     * identity is refused, as for any declared stamp.
     *
     * @param stamp the stamp to carry
     * @return this knowledge set
     * @throws IllegalArgumentException if the stamp's identity is already declared with a
     *                                  different tuple
     */
    public KnowledgeSet stamp(Stamp stamp) {
        registry.requireStampAgreement(stamp);
        // The same stamp is the one sharing any UUID; the registry has refused another tuple.
        if (declaredStamps.stream().noneMatch(declared -> PublicId.equals(declared.publicId(), stamp.publicId()))) {
            declaredStamps.add(stamp);
        }
        return this;
    }

    /**
     * Replays the whole session — every concept and pattern builder this knowledge set
     * has opened — into the open datastore. Idempotent and repeatable: identities and stamps
     * are derived, so writing again merges to the same state. May be called mid-ledger
     * and again later; the final state is the same single continuous ledger.
     *
     * @throws IllegalStateException if any opened declaration is incomplete — a concept
     *                               or pattern with no birth scope, or a pattern whose
     *                               pending version lacks meaning or purpose
     */
    public void write() {
        replay();
        verifyReferentialClosure();
    }

    /**
     * Writes the set as a layer over a store that already holds other knowledge: an importer's
     * starter data, written before the release it is the model of. As {@link #write()}, except
     * that the closure gate covers only the references this set's own writes make. The other
     * knowledge in the store is not the set's to verify, and is not swept: a store holding a
     * terminology holds millions of semantics.
     *
     * @throws IllegalStateException if any opened declaration is incomplete, as {@link #write()}
     */
    public void writeLayer() {
        replay();
        verifyLayerClosure();
    }

    /** Replays every declaration into the open datastore, recording each entity it writes. */
    private void replay() {
        registry.clearWritten();
        for (Stamp stamp : declaredStamps) {
            registry.recordWritten(ComponentLedger.putStampEntity(stamp, EntityService.get().nidForStamp(stamp.publicId())));
        }
        // Every declared component's nid first, each under its own pattern, so a reference to
        // one not yet written resolves to it and never mints a concept's nid for a pattern or
        // semantic: concepts are written before patterns (IKE-Network/ike-issues#1313).
        for (ConceptBuilder builder : concepts.values()) {
            builder.ledger().conceptNid();
        }
        for (PatternBuilder builder : patterns.values()) {
            builder.ledger().patternNid();
        }
        for (ConceptBuilder builder : concepts.values()) {
            builder.ledger().registerSemanticNids();
        }
        for (PatternBuilder builder : patterns.values()) {
            builder.ledger().registerSemanticNids();
        }
        for (ConceptBuilder builder : concepts.values()) {
            builder.writeInto();
        }
        for (PatternBuilder builder : patterns.values()) {
            builder.writeInto();
        }
    }

    /**
     * The referential-integrity closure gate (IKE-Network/ike-issues#937). After the set
     * is written, every reference a component makes — a semantic's referenced component,
     * pattern, and component-valued fields (a facade field directly, every member of a
     * component-id list or set field, and every concept a logical-expression field's
     * vertices cite as meaning, property key, or property value); a pattern's meaning,
     * purpose, and each field definition's meaning, purpose, and data type; and each
     * stamp version's status, author, module, and path — must resolve to a component
     * that is <em>present</em> in the store, i.e. within the set's closure (its own
     * declarations plus whatever base or declared dependency was loaded first). A
     * reference to a component with no entity is a dangling reference: it is silently
     * tolerated by the ephemeral store (which answers the minted public id) but breaks
     * any consumer that loads the exported set standalone. It must never ship — the
     * build fails here, naming every offender, rather than a downstream round-trip
     * catching it.
     *
     * @throws IllegalStateException if any reference does not resolve within the closure
     */
    private void verifyReferentialClosure() {
        List<String> dangling = new ArrayList<>();
        EntityStore.current().forEachSemanticNid(nid -> requireReferencesPresent(dangling, EntityHandle.get(nid).orNull()));
        EntityStore.current().forEachPatternNid(nid -> requireReferencesPresent(dangling, EntityHandle.get(nid).orNull()));
        EntityStore.current().forEachStampNid(nid -> requireReferencesPresent(dangling, EntityHandle.get(nid).orNull()));
        reportClosure(dangling, "");
    }

    /**
     * The closure gate of a layer ({@link #writeLayer()}): the gate of
     * {@link #verifyReferentialClosure()}, over the entities this set's replay wrote, each as
     * written, so only the references its own versions make.
     *
     * @throws IllegalStateException if any reference does not resolve and closure is enforced
     */
    private void verifyLayerClosure() {
        List<String> dangling = new ArrayList<>();
        for (Entity<?> entity : registry.written()) {
            requireReferencesPresent(dangling, entity);
        }
        reportClosure(dangling, " of the set's own writes");
    }

    /**
     * Records every reference one entity makes that does not resolve: a semantic's referenced
     * component, pattern and component-valued fields; a pattern's meaning, purpose and field
     * definitions; a stamp's status, author, module and path. A concept makes none of its own.
     *
     * @param dangling the accumulating list of dangling-reference descriptions
     * @param entity   the entity, or {@code null} for a nid with no entity
     */
    private static void requireReferencesPresent(List<String> dangling, Entity<?> entity) {
        switch (entity) {
            case SemanticEntity<?> semantic -> {
                requirePresent(dangling, semantic, "referenced component", semantic.referencedComponentNid());
                requirePresent(dangling, semantic, "pattern", semantic.patternNid());
                for (SemanticEntityVersion version : semantic.versions()) {
                    for (Object field : version.fieldValues()) {
                        requireFieldReferencesPresent(dangling, semantic, field);
                    }
                }
            }
            case PatternEntity<?> pattern -> {
                for (PatternEntityVersion version : pattern.versions()) {
                    requirePresent(dangling, pattern, "pattern meaning", version.semanticMeaningNid());
                    requirePresent(dangling, pattern, "pattern purpose", version.semanticPurposeNid());
                    for (FieldDefinitionForEntity fieldDefinition : version.fieldDefinitions()) {
                        requirePresent(dangling, pattern, "field-definition meaning", fieldDefinition.meaningNid());
                        requirePresent(dangling, pattern, "field-definition purpose", fieldDefinition.purposeNid());
                        requirePresent(dangling, pattern, "field-definition data type", fieldDefinition.dataTypeNid());
                    }
                }
            }
            case StampEntity<?> stamp -> {
                for (StampEntityVersion version : stamp.versions()) {
                    requirePresent(dangling, stamp, "stamp status", version.stateNid());
                    requirePresent(dangling, stamp, "stamp author", version.authorNid());
                    requirePresent(dangling, stamp, "stamp module", version.moduleNid());
                    requirePresent(dangling, stamp, "stamp path", version.pathNid());
                }
            }
            case null, default -> {
            }
        }
    }

    /**
     * Reports a closure gate's result: every dangling reference, loudly, and fatally when
     * closure is enforced.
     *
     * @param dangling the dangling-reference descriptions
     * @param scope    what was swept, for the report ({@code ""} for the whole store)
     * @throws IllegalStateException if any reference does not resolve and closure is enforced
     */
    private void reportClosure(List<String> dangling, String scope) {
        if (!dangling.isEmpty()) {
            StringBuilder message = new StringBuilder("Knowledge set referential-closure violation")
                    .append(scope).append(" — ")
                    .append(dangling.size())
                    .append(" dangling reference(s). Every reference must resolve within the set's closure")
                    .append(" (its own declarations plus declared external dependencies); an undeclared")
                    .append(" reference — most often a raw EntityProxy.make(...) or a conceptRef/patternRef")
                    .append(" to a component never declared — must be declared in ike-terms or in a declared")
                    .append(" dependency:");
            dangling.stream().sorted().distinct().forEach(entry -> message.append("\n  ").append(entry));
            String violation = message.toString();
            // Universal detection: always report loudly. Fatality is opt-in
            // (IKE-Network/ike-issues#937 Phase 1): a self-contained set that must be closed
            // sets {@code -DknowledgeSet.enforceClosure=true} and fails the build; a domain set
            // that legitimately references a foundation it does not declare only warns, until
            // Phase 2's external-dependency declaration lets the gate resolve those references.
            LOG.error(violation);
            if (Boolean.getBoolean(ENFORCE_CLOSURE_PROPERTY)) {
                throw new IllegalStateException(violation);
            }
        } else {
            LOG.info("Knowledge set {} referential closure{} verified — 0 dangling references"
                            + " (enforcement {}).", uuid, scope,
                    Boolean.getBoolean(ENFORCE_CLOSURE_PROPERTY) ? "on" : "off");
        }
    }

    /**
     * Sweeps one semantic field value for component references, by field shape: a facade
     * field is itself a reference; a component-id list or set field references every
     * member; a logical-expression field (a directed graph or tree) references each
     * vertex's meaning, each vertex property key, and every component-valued vertex
     * property — the surface where stated-definition parents and role types live. Other
     * field shapes (strings, numbers, instants, byte arrays) carry no references.
     *
     * @param dangling the accumulating list of dangling-reference descriptions
     * @param source   the semantic whose field is being swept
     * @param field    the field value
     */
    private static void requireFieldReferencesPresent(List<String> dangling, Entity<?> source, Object field) {
        switch (field) {
            case EntityFacade facade -> requirePresent(dangling, source, "field value", facade.nid());
            case LongIdCollection members -> members.forEach(memberNid ->
                    requirePresent(dangling, source, "component-id field member", memberNid));
            case DiGraphAbstract<?> graph -> {
                for (EntityVertex vertex : graph.vertexMap()) {
                    requirePresent(dangling, source, "graph vertex meaning", vertex.getMeaningNid());
                    vertex.properties().forEachKeyValue((propertyNid, value) -> {
                        requirePresent(dangling, source, "graph vertex property key", propertyNid);
                        if (value instanceof EntityFacade facade) {
                            requirePresent(dangling, source, "graph vertex property value", facade.nid());
                        }
                    });
                }
            }
            default -> {
            }
        }
    }

    /**
     * Records a dangling reference if {@code referenceNid} has no entity in the store.
     *
     * @param dangling     the accumulating list of dangling-reference descriptions
     * @param source       the component making the reference
     * @param role         the role the reference plays (e.g. {@code "pattern"})
     * @param referenceNid the referenced component's nid
     */
    private static void requirePresent(List<String> dangling, Entity<?> source, String role, long referenceNid) {
        if (EntityHandle.get(referenceNid).isPresent()) {
            return;
        }
        String target;
        try {
            target = PrimitiveData.publicId(referenceNid).idString();
        } catch (RuntimeException e) {
            target = "nid=" + referenceNid;
        }
        dangling.add("absent " + role + " " + target + " referenced by "
                + source.getClass().getSimpleName() + " " + source.publicId().idString());
    }

    /**
     * The declarations this session has opened, in declaration order — the read surface
     * for tooling: bindings generation, draft reports, and the release verifier.
     *
     * @return one {@link Declaration} per opened concept and pattern builder
     */
    public List<Declaration> declarations() {
        List<Declaration> result = new ArrayList<>();
        for (ConceptBuilder builder : concepts.values()) {
            result.add(new Declaration(Declaration.Kind.CONCEPT, builder.ledger().birthFqn,
                    builder.publicId(), builder.ledger().currentDefinition(), bindingsOf(builder.ledger())));
        }
        for (PatternBuilder builder : patterns.values()) {
            result.add(new Declaration(Declaration.Kind.PATTERN, builder.ledger().birthFqn,
                    builder.publicId(), builder.ledger().currentDefinition(), bindingsOf(builder.ledger())));
        }
        return result;
    }

    /**
     * Declares a stamp of this set ({@link #stamp(Stamp)}) and binds it in a binding class
     * under a constant name: the generated class carries it as a
     * {@link dev.ikm.tinkar.terms.DeclaredStamp}, so code that authors under the set's stamps
     * names them as it names the set's components.
     *
     * @param stamp        the stamp
     * @param bindingClass a binding class this set declares
     * @param constant     the constant's name, a Java identifier
     * @return this knowledge set
     * @throws IllegalArgumentException if the name is not a Java identifier
     * @throws IllegalStateException    if the class is not this set's, or the stamp is already
     *                                  bound in it under another name
     */
    public KnowledgeSet bindStamp(Stamp stamp, BindingClass bindingClass, String constant) {
        if (!BindingClass.isJavaIdentifier(constant)) {
            throw new IllegalArgumentException("A binding must be a Java identifier: \"" + constant + "\"");
        }
        if (!bindingClass.equals(bindingClasses.get(bindingClass.name()))) {
            throw new IllegalStateException("A stamp is bound in " + bindingClass.name()
                    + ", which this set does not declare");
        }
        stamp(stamp);
        for (StampBinding prior : stampBindings) {
            if (prior.bindingClass().equals(bindingClass) && prior.stamp().publicId().equals(stamp.publicId())) {
                if (!prior.constant().equals(constant)) {
                    throw new IllegalStateException("The stamp is bound in " + bindingClass.name() + " as "
                            + prior.constant() + "; a stamp has one name in a binding class, not also " + constant);
                }
                return this;
            }
        }
        stampBindings.add(new StampBinding(stamp, bindingClass, constant));
        return this;
    }

    /**
     * The stamps this set binds, in binding order.
     *
     * @return the stamp bindings
     */
    public List<StampBinding> stampBindings() {
        return List.copyOf(stampBindings);
    }

    /**
     * A stamp's name in a binding class.
     *
     * @param stamp        the stamp
     * @param bindingClass the binding class
     * @param constant     the constant's name
     */
    public record StampBinding(Stamp stamp, BindingClass bindingClass, String constant) {
    }

    /**
     * Declares a binding class of this set: a generated class its declarations bind
     * components into. Declared once, in the ledger; declarations then refer to it.
     *
     * @param name the generated class's simple name, a Java identifier
     * @return the binding class
     * @throws IllegalStateException if the set already declares a binding class of the name
     */
    public BindingClass bindingClass(String name) {
        return bindingClass(null, name);
    }

    /**
     * Declares a binding class of this set generated into a package of its own rather than the
     * package of the set's bindings: the kernel, for one, which tinkar-core commits into
     * {@code dev.ikm.tinkar.terms}.
     *
     * @param packageName the class's package, or {@code null} for the package of the set's bindings
     * @param name        the generated class's simple name, a Java identifier
     * @return the binding class
     * @throws IllegalStateException if the set already declares a binding class of the name
     */
    public BindingClass bindingClass(String packageName, String name) {
        BindingClass bindingClass = new BindingClass(uuid, packageName, name);
        if (bindingClasses.putIfAbsent(name, bindingClass) != null) {
            throw new IllegalStateException("The binding class " + name + " is already declared; a binding class "
                    + "is declared once, and declarations refer to it");
        }
        return bindingClass;
    }

    /**
     * Binds a component this set declares, found by its identity, in a binding class: for
     * binding classes declared apart from the components they name, such as the kernel, whose
     * members are declared throughout the ledger.
     *
     * @param identity     the component's identity; any of its UUIDs finds it
     * @param bindingClass a binding class this set declares
     * @param constant     the constant's name, a Java identifier
     * @return this knowledge set
     * @throws IllegalArgumentException if the set declares no component with the identity
     * @throws IllegalStateException    if the component is bound in the class under another name
     */
    public KnowledgeSet bind(PublicId identity, BindingClass bindingClass, String constant) {
        for (ConceptBuilder builder : concepts.values()) {
            if (PublicId.equals(identity, builder.publicId())) {
                builder.binding(bindingClass, constant);
                return this;
            }
        }
        for (PatternBuilder builder : patterns.values()) {
            if (PublicId.equals(identity, builder.publicId())) {
                builder.binding(bindingClass, constant);
                return this;
            }
        }
        throw new IllegalArgumentException("The set declares no component " + identity.idString()
                + " to bind in " + bindingClass.name() + " as " + constant);
    }

    /**
     * The binding classes this set declares, in declaration order.
     *
     * @return the declared binding classes
     */
    public List<BindingClass> bindingClasses() {
        return List.copyOf(bindingClasses.values());
    }

    private Map<BindingClass, String> bindingsOf(ComponentLedger ledger) {
        for (BindingClass bindingClass : ledger.bindings.keySet()) {
            if (!bindingClass.equals(bindingClasses.get(bindingClass.name()))) {
                throw new IllegalStateException(ledger.birthFqn + " is bound in " + bindingClass.name()
                        + ", which this set does not declare");
            }
        }
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(ledger.bindings));
    }

    /**
     * One opened declaration of a knowledge set: its kind, the fully qualified name at
     * birth (the identity seed), the derived identity, and the current definition text if
     * the ledger declared one.
     *
     * @param kind       concept or pattern
     * @param birthFqn   the fully qualified name at birth
     * @param publicId   the identity — derived {@code T5(setUuid, birthFqn)}, or the
     *                   declared identity the ledger adopted
     * @param definition the current text of the first live definition description, if any
     * @param bindings   the component's name in each binding class it is bound in; empty
     *                   when it is bound in none, and named in the set's default class
     */
    public record Declaration(Kind kind, String birthFqn, PublicId publicId, Optional<String> definition,
                              Map<BindingClass, String> bindings) {

        /** The kind of a declaration. */
        public enum Kind {
            /** A concept declaration. */
            CONCEPT,
            /** A pattern declaration. */
            PATTERN
        }
    }

    /**
     * Resolves the identity a birth FQN carries in this knowledge set, as a reference
     * handle — for citing a concept (for example in a stated axiom) without opening its
     * builder. An opened declaration answers with its actual identity — declared or
     * derived; an FQN not yet opened answers with the derivation, so a reference to a
     * declared-identity concept must follow its declaration.
     *
     * @param birthFqn the concept's fully qualified name at birth
     * @return a concept proxy carrying the identity and the given name as its description
     */
    @SuppressWarnings("facade-check") // declared constants hold these proxies
    public EntityProxy.Concept conceptRef(String birthFqn) {
        ConceptBuilder opened = concepts.get(birthFqn);
        if (opened == null) {
            derivedReferencesIssued.add(birthFqn);
            return EntityProxy.Concept.make(birthFqn, PublicIds.of(uuidFor(birthFqn)));
        }
        return EntityProxy.Concept.make(birthFqn, opened.publicId());
    }

    /**
     * Resolves the identity a birth FQN carries in this knowledge set, as a pattern
     * reference handle — for citing a pattern without opening its builder. An opened
     * declaration answers with its actual identity — declared or derived; an FQN not yet
     * opened answers with the derivation, so a reference to a declared-identity pattern
     * must follow its declaration.
     *
     * @param birthFqn the pattern's fully qualified name at birth
     * @return a pattern proxy carrying the identity and the given name as its description
     */
    @SuppressWarnings("facade-check") // declared constants hold these proxies
    public EntityProxy.Pattern patternRef(String birthFqn) {
        PatternBuilder opened = patterns.get(birthFqn);
        if (opened == null) {
            derivedReferencesIssued.add(birthFqn);
            return EntityProxy.Pattern.make(birthFqn, PublicIds.of(uuidFor(birthFqn)));
        }
        return EntityProxy.Pattern.make(birthFqn, opened.publicId());
    }

    /**
     * Derives the type-5 UUID this knowledge set assigns to a name — the set's UUID is
     * the T5 namespace.
     *
     * @param name the identity seed — for concepts and patterns, the fully qualified name at birth
     * @return {@code T5(setUuid, name)}
     */
    public UUID uuidFor(String name) {
        return UuidT5Generator.get(uuid, name);
    }

    private static void requireMeaningful(String fullyQualifiedName, String kind) {
        if (fullyQualifiedName == null || fullyQualifiedName.isBlank()) {
            throw new IllegalArgumentException(
                    "A " + kind + " declaration requires a meaningful fully qualified name");
        }
    }

    private void requireReferenceFollowsDeclaration(String fullyQualifiedName, PublicId declaredIdentity) {
        if (declaredIdentity == null || !derivedReferencesIssued.contains(fullyQualifiedName)) {
            return;
        }
        UUID derived = uuidFor(fullyQualifiedName);
        if (declaredIdentity.uuidCount() == 1 && declaredIdentity.contains(derived)) {
            return;
        }
        throw new IllegalArgumentException(
                "\"" + fullyQualifiedName + "\" was referenced before this declared-identity"
                        + " declaration, and the reference answered the derived identity " + derived
                        + " — a reference to a declared-identity component must follow its declaration");
    }

    private static PublicId requireDeclared(PublicId declaredIdentity, String derivedForm) {
        if (declaredIdentity == null || declaredIdentity.uuidCount() == 0) {
            throw new IllegalArgumentException(
                    "A declared identity requires a PublicId with at least one UUID — use "
                            + derivedForm + " for the derived identity");
        }
        return declaredIdentity;
    }

    private static void requireIdentityAgreement(String fullyQualifiedName, PublicId openedIdentity,
                                                 PublicId declaredIdentity) {
        // Identity-exact agreement: the same UUIDs, in whatever order each lists them
        // (compareTo compares the sorted UUIDs whole). No UUID among them is first.
        if (declaredIdentity != null && declaredIdentity.compareTo(openedIdentity) != 0) {
            throw new IllegalArgumentException(
                    "\"" + fullyQualifiedName + "\" is already opened with identity " + openedIdentity
                            + " — cannot resume it with declared identity " + declaredIdentity);
        }
    }
}
