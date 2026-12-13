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
package dev.ikm.tinkar.reasoner.elksnomed;

import dev.ikm.tinkar.terms.KernelConcept;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.collections.api.factory.primitive.LongLists;
import org.eclipse.collections.api.factory.primitive.LongSets;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.primitive.MutableLongList;
import org.eclipse.collections.api.set.primitive.MutableLongSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.ikm.elk.snomed.interval.Interval;
import dev.ikm.elk.snomed.model.Concept;
import dev.ikm.elk.snomed.model.ConcreteRole;
import dev.ikm.elk.snomed.model.ConcreteRole.ValueType;
import dev.ikm.elk.snomed.model.ConcreteRoleType;
import dev.ikm.elk.snomed.model.Definition;
import dev.ikm.elk.snomed.model.DefinitionType;
import dev.ikm.elk.snomed.model.NestedRole;
import dev.ikm.elk.snomed.model.Role;
import dev.ikm.elk.snomed.model.RoleGroup;
import dev.ikm.elk.snomed.model.RoleType;
import dev.ikm.elk.snomed.model.SnomedEntity;
import dev.ikm.tinkar.common.id.LongIdList;
import dev.ikm.tinkar.common.service.DiagnosticText;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.service.TrackingCallable;
import dev.ikm.tinkar.coordinate.logic.LogicCoordinateRecord;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.stamp.calculator.StampCalculator;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculator;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.DiTreeText;
import dev.ikm.tinkar.entity.graph.EntityVertex;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiomSemantic;
import dev.ikm.tinkar.ext.lang.owl.IntervalUtil;
import dev.ikm.tinkar.reasoner.service.UnsupportedReasonerProcessIncremental;
import dev.ikm.tinkar.terms.ConceptFacade;
import dev.ikm.tinkar.terms.PatternFacade;

public class ElkSnomedDataBuilder {

	private static final Logger LOG = LoggerFactory.getLogger(ElkSnomedDataBuilder.class);

	private static final boolean log_property_sets = false;

	private final ViewCalculator viewCalculator;

	private final PatternFacade statedAxiomPattern;

	private final ElkSnomedData data;

	private TrackingCallable<?> progressUpdater = null;
	private final AtomicInteger emptyDefinitionCount = new AtomicInteger();
	/** Sufficient sets with nothing in them, filtered out as the definitions were read. */
	private final AtomicInteger emptySufficientSetCount = new AtomicInteger();
	/** Concepts the filter left with no definition, and so out of the reasoner concept set. */
	private final AtomicInteger leftOutConceptCount = new AtomicInteger();

	public ElkSnomedDataBuilder(ViewCalculator viewCalculator, PatternFacade statedAxiomPattern, ElkSnomedData data) {
		super();
		this.viewCalculator = viewCalculator;
		this.statedAxiomPattern = statedAxiomPattern;
		this.data = data;
	}

	public void setProgressUpdater(TrackingCallable<?> progressUpdater) {
		this.progressUpdater = progressUpdater;
	}

	private void updateProgress(int count, int total) {
		if (progressUpdater != null && count % 100 == 0)
			progressUpdater.updateProgress(count, total);
	}

	private boolean isCancelled() {
		return progressUpdater != null && progressUpdater.isCancelled();
	}

	private int computeTotalCount() {
		// Counted without reading them: the build reads them after (IKE-Network/ike-issues#1249).
		return EntityService.get().countSemanticsOfPattern(statedAxiomPattern.nid());
	}

	public void build() throws Exception {
		final int totalCount = computeTotalCount();
		LOG.info("Total axioms: " + totalCount);
		if (progressUpdater != null)
			progressUpdater.updateMessage(String.format("Total axioms: %,d", totalCount));
		updateProgress(0, totalCount);
		final AtomicInteger processedCount = new AtomicInteger();
		LogicCoordinateRecord logicCoordinate = viewCalculator.logicCalculator().logicCoordinateRecord();
		AtomicInteger ex_cnt = new AtomicInteger();
		viewCalculator.forEachSemanticVersionOfPatternParallel(logicCoordinate.statedAxiomsPatternNid(),
				(semanticEntityVersion, _) -> {
					// The parallel traversal cannot be stopped from inside, so once cancelled each
					// remaining axiom is skipped instead — it is processing them that takes the time.
					if (isCancelled()) {
						return;
					}
					try {
						if (semanticEntityVersion.active()) {
							processDefinition(semanticEntityVersion);
							data.incrementActiveConceptCount();
						} else {
							data.incrementInactiveConceptCount();
						}
						updateProgress(processedCount.incrementAndGet(), totalCount);
					} catch (Exception ex) {
						int errorCount = ex_cnt.incrementAndGet();
						if (errorCount <= 10) {
							long conceptNid = semanticEntityVersion.referencedComponentNid();
							long semanticNid = semanticEntityVersion.chronology().nid();
							LOG.error("Error processing stated axiom semantic nid={} for concept nid={} ({})",
									semanticNid, conceptNid, PrimitiveData.text(conceptNid));
							LOG.error("Semantic pattern nid={} ({})",
									semanticEntityVersion.patternNid(),
									PrimitiveData.text(semanticEntityVersion.patternNid()));
							LOG.error("Definition field: {}", semanticEntityVersion.fieldValues().getFirst());
							LOG.error(ex.getMessage());
							LOG.error("", ex);
						}
					}
				});
		if (isCancelled()) {
			throw new CancellationException("Reasoner cancelled while extracting stated axioms");
		}
		processLastActiveDefinitions(logicCoordinate.statedAxiomsPatternNid());
		buildRoleConcepts();
		data.initializeReasonerConceptSet();
		LOG.info("Reasoner concept set size: {}, concepts loaded: {}",
				data.getReasonerConceptSet().size(), data.getConcepts().size());
		for (Concept con : data.getConcepts()) {
			if (con.getDefinitions().isEmpty() && !data.isLeftOutOfReasonerConceptSet(con.getId()))
				LOG.warn("No definitions: " + con.getId() + " " + PrimitiveData.text(con.getId()));
		}
		updateProgress(totalCount, totalCount);
		if (progressUpdater != null)
			progressUpdater.updateMessage(String.format("Total processed: %,d Active concepts: %,d ", processedCount.get(), data.getActiveConceptCount()));

		LOG.info("Total processed: " + totalCount);
		if (emptySufficientSetCount.get() > 10)
			LOG.warn("Empty sufficient sets filtered out: {}", emptySufficientSetCount.get());
		if (leftOutConceptCount.get() > 10)
			LOG.warn("Concepts left with no definition, and out of the reasoner concept set: {}",
					leftOutConceptCount.get());
		LOG.info("Active concepts: " + data.getActiveConceptCount());
		LOG.info("Inactive concepts: " + data.getInactiveConceptCount());
		if (ex_cnt.get() != 0) {
			String msg = "Exceptions: " + ex_cnt.get();
			LOG.error(msg);
			throw new Exception(msg);
		}
	}

	/**
	 * Gives each concept a definition names, but whose own definition is retired, the definition
	 * it last had: the one it had when the naming definition was written, as when a layer built on
	 * an earlier edition names a concept the current edition retires. A last active definition can
	 * name other retired concepts, so this repeats until it reaches no new one. A concept with no
	 * active definition in any version stays without one, and the taxonomy places it under the root.
	 */
	private void processLastActiveDefinitions(long statedAxiomsPatternNid) {
		MutableLongSet tried = LongSets.mutable.empty();
		int found = 0;
		while (true) {
			// A concept the filter left out was read, and stated nothing: it is not a retired one.
			long[] undefined = data.getConcepts().stream()
					.filter(con -> con.getDefinitions().isEmpty() && con.getGciDefinitions().isEmpty())
					.mapToLong(Concept::getId)
					.filter(nid -> !tried.contains(nid) && !data.isLeftOutOfReasonerConceptSet(nid)).toArray();
			if (undefined.length == 0)
				break;
			for (long conceptNid : undefined) {
				tried.add(conceptNid);
				Optional<SemanticEntityVersion> lastActive = lastActiveDefinition(conceptNid, statedAxiomsPatternNid);
				if (lastActive.isPresent()) {
					found++;
					LOG.info("Last active definition, as of {}, for retired concept nid={} ({})",
							Instant.ofEpochMilli(lastActive.get().stamp().time()), conceptNid,
							PrimitiveData.text(conceptNid));
					processDefinition(lastActive.get());
				}
			}
		}
		if (found != 0)
			LOG.info("Last active definitions used: {}", found);
	}

	/**
	 * The latest active version of the concept's stated definition: under the view, or, when that
	 * version is retired, as it stood just before the version that retired it.
	 */
	private Optional<SemanticEntityVersion> lastActiveDefinition(long conceptNid, long statedAxiomsPatternNid) {
		MutableLongList semanticNids = LongLists.mutable.empty();
		EntityService.get().forEachSemanticForComponentOfPattern(conceptNid, statedAxiomsPatternNid,
				semantic -> semanticNids.add(semantic.nid()));
		for (long semanticNid : semanticNids.toArray()) {
			StampCalculator calculator = viewCalculator.stampCalculator();
			Latest<SemanticEntityVersion> latest = calculator.latest(semanticNid);
			while (latest.isPresent() && !latest.get().active()) {
				calculator = calculator.stampCoordinate().toStampCoordinateRecord()
						.withStampPositionTime(latest.get().stamp().time() - 1).stampCalculator();
				latest = calculator.latest(semanticNid);
			}
			if (latest.isPresent())
				return Optional.of(latest.get());
		}
		return Optional.empty();
	}

	/**
	 * Places each role type in the concept taxonomy under the concepts of its super role types, as
	 * SNOMED CT places an attribute. A role type with no super role type is a root of the role
	 * hierarchy — SNOMED CT's concept model attribute roots, the IKE starter set's Role type — and its
	 * concept keeps the definition it is stated with, which places it in the taxonomy: rebuilt from
	 * its super role types it would have no parent, and every role under it would fall out of the
	 * taxonomy with it.
	 */
	private void buildRoleConcepts() {
		// Should eventually do this in the write back of inferred
		for (RoleType role : data.getRoleTypes()) {
			if (role.getSuperRoleTypes().isEmpty()) {
				continue;
			}
			Definition def = replaceDefinitions(role.getId());
			for (RoleType sup_role : role.getSuperRoleTypes()) {
				def.addSuperConcept(data.getOrCreateConcept(sup_role.getId()));
			}
		}
		for (ConcreteRoleType role : data.getConcreteRoleTypes()) {
			if (role.getSuperConcreteRoleTypes().isEmpty()) {
				continue;
			}
			Definition def = replaceDefinitions(role.getId());
			for (ConcreteRoleType sup_role : role.getSuperConcreteRoleTypes()) {
				def.addSuperConcept(data.getOrCreateConcept(sup_role.getId()));
			}
		}
	}

	/** The role type's concept, its stated definitions replaced by one new primitive definition, returned. */
	private Definition replaceDefinitions(long roleNid) {
		Concept con = data.getOrCreateConcept(roleNid);
		if (!con.getDefinitions().isEmpty()) {
			LOG.error("Has defs: " + con);
			con.removeAllDefinitions();
		}
		Definition def = new Definition();
		def.setDefinitionType(DefinitionType.SubConcept);
		con.addDefinition(def);
		return def;
	}

	public Concept processDelete(long nid) {
		if (data.getConcept(nid) != null) {
			return data.deleteConcept(nid);
		}
		if (data.getRoleType(nid) != null) {
			RoleType role = data.getRoleType(nid);
			throw new UnsupportedReasonerProcessIncremental(
					"Delete: " + role.getClass() + " " + DiagnosticText.component(nid));
		}
		if (data.getConcreteRoleType(nid) != null) {
			ConcreteRoleType role = data.getConcreteRoleType(nid);
			throw new UnsupportedReasonerProcessIncremental(
					"Delete: " + role.getClass() + " " + DiagnosticText.component(nid));
		}
		return null;
	}

	public Concept processUpdate(SemanticEntityVersion update) {
		long nid = update.referencedComponentNid();
		{
			Concept concept = data.getConcept(nid);
			if (concept != null) {
				concept.removeAllDefinitions();
				concept.removeAllGciDefinitions();
			}
		}
		SnomedEntity entity = processDefinition(update);
		if (entity == null && data.isLeftOutOfReasonerConceptSet(nid)) {
			throw new UnsupportedReasonerProcessIncremental(
					"Update leaves the concept with no definition, out of the reasoner concept set: "
							+ DiagnosticText.component(nid));
		}
		if (entity == null) {
			LOG.error("\n" + PrimitiveData.text(nid) + "\n" + update);
			throw new UnsupportedReasonerProcessIncremental("processDefinition failed: " + DiagnosticText.component(nid));
		}
		return switch (entity) {
		case Concept concept -> concept;
		case RoleType role -> {
			throw new UnsupportedReasonerProcessIncremental(
					"Update: " + role.getClass() + " " + DiagnosticText.component(nid));
		}
		case ConcreteRoleType role -> {
			throw new UnsupportedReasonerProcessIncremental(
					"Update: " + role.getClass() + " " + DiagnosticText.component(nid));
		}
		default -> throw new IllegalArgumentException(
				"Unexpected value: " + entity.getClass() + " " + DiagnosticText.component(nid));
		};

	}

	private LogicalAxiomSemantic getMeaning(EntityVertex node) {
		return LogicalAxiomSemantic.get(node.getMeaningNid());
	}

	public static long getNid(EntityVertex node, ConceptFacade concept) {
		ConceptFacade cf = node.propertyFast(concept);
		return cf.nid();
	}

	private EntityVertex getFirstChildCheck(long conceptNid, EntityVertex node, DiTreeEntity definition,
			ConceptFacade meaning) {
		final ImmutableList<EntityVertex> children = definition.successors(node);
		if (children.size() != 1)
			throw new IllegalStateException(
					DiTreeText.diagnostic(node) + " can only have one child. Concept: "
							+ DiagnosticText.component(conceptNid) + " Definition:\n" + DiTreeText.diagnostic(definition));
		EntityVertex child = children.getFirst();
		if (meaning != null && child.getMeaningNid() != meaning.nid())
			throw new IllegalStateException(DiTreeText.diagnostic(node) + " can only have "
					+ DiagnosticText.name(meaning.nid()) + " for a child. Concept: "
					+ DiagnosticText.component(conceptNid) + " definition:\n" + DiTreeText.diagnostic(definition));
		return child;
	}

	private void checkRoleOperator(EntityVertex node) {
		long role_operator_nid = getNid(node, KernelConcept.ROLE_OPERATOR);
		if (role_operator_nid != KernelConcept.EXISTENTIAL_RESTRICTION.nid())
			throw new UnsupportedOperationException(
					"Role: " + DiagnosticText.component(role_operator_nid) + " not supported. ");
	}

	// This is just used to support the WriteTest ITs
	public Concept buildConcept(SemanticEntityVersion semanticEntityVersion) {
		return (Concept) processDefinition(semanticEntityVersion);
	}

	private SnomedEntity processDefinition(SemanticEntityVersion semanticEntityVersion) {
		SnomedEntity ret = null;
		long conceptNid = semanticEntityVersion.referencedComponentNid();
		DiTreeEntity definition = (DiTreeEntity) semanticEntityVersion.fieldValues().getFirst();
		EntityVertex root = definition.root();
		if (definition.successors(root).isEmpty()) {
			int emptyCount = emptyDefinitionCount.incrementAndGet();
			if (emptyCount <= 10) {
				LOG.warn("No definition for concept nid={} ({}) from semantic nid={}",
						conceptNid, PrimitiveData.text(conceptNid), semanticEntityVersion.chronology().nid());
			}
		}
		boolean filtered = false;
		for (EntityVertex child : definition.successors(root)) {
			SnomedEntity result = null;
			switch (getMeaning(child)) {
			case SUFFICIENT_SET -> {
				if (statesNothing(child, definition)) {
					// An author who adds a sufficient set and never fills it in leaves it empty.
					// Read as it stands, it would make the concept equivalent to everything.
					warnEmptySufficientSet(conceptNid, semanticEntityVersion);
					filtered = true;
					continue;
				}
				Concept concept = data.getOrCreateConcept(conceptNid);
				Definition def = new Definition();
				def.setDefinitionType(DefinitionType.EquivalentConcept);
				processDefinition(conceptNid, def, child, definition);
				concept.addDefinition(def);
				result = concept;
			}
			case NECESSARY_SET -> {
				Concept concept = data.getOrCreateConcept(conceptNid);
				Definition def = new Definition();
				def.setDefinitionType(DefinitionType.SubConcept);
				processDefinition(conceptNid, def, child, definition);
				concept.addDefinition(def);
				result = concept;
			}
			case INCLUSION_SET -> {
				Concept concept = data.getOrCreateConcept(conceptNid);
				Definition def = new Definition();
				def.setDefinitionType(DefinitionType.SubConcept);
				processDefinition(conceptNid, def, child, definition);
				concept.addGciDefinition(def);
				result = concept;
			}
			case PROPERTY_SET -> {
				processPropertySet(conceptNid, child, definition);
				result = data.getRoleType(conceptNid);
			}
			case DATA_PROPERTY_SET -> {
				processDataPropertySet(conceptNid, child, definition);
				result = data.getConcreteRoleType(conceptNid);
			}
			case INTERVAL_PROPERTY_SET -> {
				LOG.info("Interval PS: " + PrimitiveData.text(conceptNid) + "\n" + definition);
				processDataPropertySet(conceptNid, child, definition);
				data.addIntervalRoleType(data.getConcreteRoleType(conceptNid));
				result = data.getConcreteRoleType(conceptNid);
			}
			default -> throw new IllegalArgumentException("Unexpected value: " + getMeaning(child));
			}
			if (ret == null)
				ret = result;
			if (ret != result)
				throw new IllegalStateException("Expect " + ret.getClass() + " was " + result.getClass());
		}
		if (ret == null && filtered) {
			leaveOut(conceptNid, semanticEntityVersion);
		} else if (ret != null) {
			data.keepInReasonerConceptSet(conceptNid);
		}
		return ret;
	}

	/** Whether a set has nothing in it: no element, or only a conjunction of nothing. */
	private boolean statesNothing(EntityVertex set, DiTreeEntity definition) {
		for (EntityVertex element : definition.successors(set)) {
			if (getMeaning(element) != LogicalAxiomSemantic.AND || !definition.successors(element).isEmpty())
				return false;
		}
		return true;
	}

	/**
	 * Leaves a concept the filter left with no definition out of the reasoner concept set, with a
	 * warning (KEC, 2026-12-13). It is not made a concept of the reasoner here; a definition that
	 * names it still has it, as a concept with no definition of its own, but it is not classified.
	 */
	private void leaveOut(long conceptNid, SemanticEntityVersion semanticEntityVersion) {
		data.leaveOutOfReasonerConceptSet(conceptNid);
		if (leftOutConceptCount.incrementAndGet() <= 10) {
			LOG.warn("Concept left with no definition by the filter, and out of the reasoner concept set: nid={} ({}),"
					+ " semantic nid={}, as of {}", conceptNid, PrimitiveData.text(conceptNid),
					semanticEntityVersion.chronology().nid(), Instant.ofEpochMilli(semanticEntityVersion.stamp().time()));
		}
	}

	private void warnEmptySufficientSet(long conceptNid, SemanticEntityVersion semanticEntityVersion) {
		int count = emptySufficientSetCount.incrementAndGet();
		if (count <= 10) {
			LOG.warn("Empty sufficient set filtered out: concept nid={} ({}), semantic nid={}, as of {}", conceptNid,
					PrimitiveData.text(conceptNid), semanticEntityVersion.chronology().nid(),
					Instant.ofEpochMilli(semanticEntityVersion.stamp().time()));
		}
	}

	private void processDefinition(long conceptNid, Definition def, EntityVertex node, DiTreeEntity definition) {
		EntityVertex child = getFirstChildCheck(conceptNid, node, definition, null);
		switch (getMeaning(child)) {
		case AND -> {
			processAnd(def, child, definition);
		}
		case CONCEPT -> {
			long nid = getNid(child, KernelConcept.CONCEPT_REFERENCE);
			def.addSuperConcept(data.getOrCreateConcept(nid));
		}
		default -> throw new IllegalArgumentException("Unexpected value: " + getMeaning(child));
		}
	}

	private void processPropertySet(long conceptNid, EntityVertex propertySetNode, DiTreeEntity definition) {
		if (log_property_sets)
			LOG.info("PropertySet: " + PrimitiveData.text(conceptNid) + " " + propertySetNode + "\n" + definition);
		EntityVertex child = getFirstChildCheck(conceptNid, propertySetNode, definition, KernelConcept.AND);
		for (EntityVertex node : definition.successors(child)) {
			switch (getMeaning(node)) {
			case CONCEPT -> {
				ConceptFacade nodeConcept = node.propertyFast(KernelConcept.CONCEPT_REFERENCE);
				RoleType roleType = data.getOrCreateRoleType(conceptNid);
				if (nodeConcept.nid() == KernelConcept.TRANSITIVE_PROPERTY.nid()) {
					roleType.setTransitive(true);
				} else if (nodeConcept.nid() == KernelConcept.REFLEXIVE_PROPERTY.nid()) {
					roleType.setReflexive(true);
				} else {
					roleType.addSuperRoleType(data.getOrCreateRoleType(nodeConcept.nid()));
				}
			}
			case PROPERTY_SEQUENCE_IMPLICATION -> {
				RoleType roleType = data.getOrCreateRoleType(conceptNid);
				ConceptFacade ppi = node.propertyFast(KernelConcept.PROPERTY_SEQUENCE_IMPLICATION);
				if (ppi.nid() != conceptNid)
					throw new IllegalStateException(
							"Property chain malformed. Concept: " + DiagnosticText.component(conceptNid)
									+ " definition:\n" + DiTreeText.diagnostic(definition));
				LongIdList ps = node.propertyFast(KernelConcept.PROPERTY_SEQUENCE);
				if (ps == null)
					throw new IllegalStateException(
							"Property chain malformed. Expected " + DiagnosticText.name(KernelConcept.PROPERTY_SEQUENCE.nid())
									+ " Concept: " + DiagnosticText.component(conceptNid)
									+ " definition:\n" + DiTreeText.diagnostic(definition));
				if (ps.size() < 2)
					throw new IllegalStateException("Property chain of " + ps.size() + " role. Concept: "
							+ DiagnosticText.component(conceptNid) + " definition:\n" + DiTreeText.diagnostic(definition));
				if (ps.size() == 2 && ps.get(0) == conceptNid && roleType.getChained() == null) {
					// The right identity SNOMED CT states, R ∘ S ⊑ R, which the normal form reads.
					roleType.setChained(data.getOrCreateRoleType(ps.get(1)));
				} else {
					// Any other chain implying this role, R1 ∘ … ∘ Rn ⊑ R.
					List<RoleType> chain = new ArrayList<>(ps.size());
					for (int i = 0; i < ps.size(); i++) {
						chain.add(data.getOrCreateRoleType(ps.get(i)));
					}
					roleType.addChain(chain);
				}
			}
			default -> throw new UnsupportedOperationException("Can't handle: " + DiTreeText.diagnostic(node) + " in:\n" + DiTreeText.diagnostic(definition));
			}
		}
	}

	private void processDataPropertySet(long conceptNid, EntityVertex propertySetNode, DiTreeEntity definition) {
		if (log_property_sets)
			LOG.info("DataPropertySet: " + PrimitiveData.text(conceptNid) + " " + propertySetNode + "\n" + definition);
		EntityVertex child = getFirstChildCheck(conceptNid, propertySetNode, definition, KernelConcept.AND);
		for (EntityVertex node : definition.successors(child)) {
			switch (getMeaning(node)) {
			case CONCEPT -> {
				ConceptFacade nodeConcept = node.propertyFast(KernelConcept.CONCEPT_REFERENCE);
				ConcreteRoleType roleType = data.getOrCreateConcreteRoleType(conceptNid);
				roleType.addSuperConcreteRoleType(data.getOrCreateConcreteRoleType(nodeConcept.nid()));
			}
			default -> throw new UnsupportedOperationException("Can't handle: " + DiTreeText.diagnostic(node) + " in:\n" + DiTreeText.diagnostic(definition));
			}
		}
	}

	private void processAnd(Definition def, EntityVertex node, DiTreeEntity definition) {
		for (EntityVertex child : definition.successors(node)) {
			processAtom(def, child, definition);
		}
	}

	private void processAtom(Definition def, EntityVertex child, DiTreeEntity definition) {
		switch (getMeaning(child)) {
		case CONCEPT -> {
			long concept_nid = getNid(child, KernelConcept.CONCEPT_REFERENCE);
			def.addSuperConcept(data.getOrCreateConcept(concept_nid));
		}
		case ROLE -> {
			checkRoleOperator(child);
			long role_type_nid = getNid(child, KernelConcept.ROLE_TYPE);
			if (role_type_nid == KernelConcept.ROLE_GROUP.nid()) {
				// TODO Placeholder for now so the tests work
//				data.getOrCreateRoleType(role_type_nid);
				processRoleGroup(def, child, definition);
			} else {
				EntityVertex restriction = getFirstChildCheck(-1, child, definition, null);
				if (getMeaning(restriction) == LogicalAxiomSemantic.CONCEPT) {
					def.addUngroupedRole(makeRole(child, definition));
				} else {
					// ∃R.(…): the filler is an expression, read as a definition's content.
					RoleType role_type = data.getOrCreateRoleType(role_type_nid);
					def.addNestedRole(new NestedRole(role_type, filler(restriction, definition)));
				}
			}
		}
		case FEATURE -> {
			ConcreteRole role = makeConcreteRole(child, definition);
			def.addUngroupedConcreteRole(role);
		}
		case INTERVAL_ROLE -> {
			ConcreteRole role = makeIntervalRole(child, definition);
			def.addUngroupedConcreteRole(role);
		}
		case DISJOINT_WITH -> {
			// A and B have no instance in common; the reasoner states DisjointClasses(A, B).
			long disjoint_nid = getNid(child, KernelConcept.DISJOINT_WITH);
			def.addDisjointConcept(data.getOrCreateConcept(disjoint_nid));
		}
		default -> throw new IllegalArgumentException("Unexpected value: " + getMeaning(child));
		}
	}

	/** A nested restriction's filler: a conjunction, or a single role or feature. */
	private Definition filler(EntityVertex restriction, DiTreeEntity definition) {
		Definition filler = new Definition();
		if (getMeaning(restriction) == LogicalAxiomSemantic.AND) {
			processAnd(filler, restriction, definition);
		} else {
			processAtom(filler, restriction, definition);
		}
		return filler;
	}

	private Role makeRole(EntityVertex node, DiTreeEntity definition) {
		EntityVertex child = getFirstChildCheck(-1, node, definition, null);
		long role_type_nid = getNid(node, KernelConcept.ROLE_TYPE);
		RoleType role_type = data.getOrCreateRoleType(role_type_nid);
		if (getMeaning(child) != LogicalAxiomSemantic.CONCEPT)
			throw new UnsupportedOperationException("A role's restriction must be a concept, not "
					+ getMeaning(child) + " (role groups do not nest restrictions): "
					+ DiTreeText.diagnostic(definition));
		long concept_nid = getNid(child, KernelConcept.CONCEPT_REFERENCE);
		return new Role(role_type, data.getOrCreateConcept(concept_nid));
	}

	private ConcreteRole makeConcreteRole(EntityVertex node, DiTreeEntity definition) {
		long role_type_nid = getNid(node, KernelConcept.FEATURE_TYPE);
		ConcreteRoleType role_type = data.getOrCreateConcreteRoleType(role_type_nid);
		Object value = node.propertyFast(KernelConcept.LITERAL_VALUE);
		ValueType value_type = switch (value) {
		case BigDecimal _ -> ValueType.Decimal;
		case Double _ -> ValueType.Double;
		case Float _ -> ValueType.Float;
		case Integer _ -> ValueType.Integer;
		case String _ -> ValueType.String;
        case Long _ -> ValueType.Long;
		default -> throw new UnsupportedOperationException("Value type: " + value.getClass().getName());
		};
		return new ConcreteRole(role_type, value.toString(), value_type);
	}

	private ConcreteRole makeIntervalRole(EntityVertex node, DiTreeEntity definition) {
		long role_type_nid = getNid(node, KernelConcept.INTERVAL_ROLE_TYPE);
		ConcreteRoleType role_type = data.getOrCreateConcreteRoleType(role_type_nid);
		data.addIntervalRoleType(role_type);
		Interval interval = IntervalUtil.makeInterval(node);
//		LOG.info(">>>>>" + getIntervalRoleString(viewCalculator, node));
		return new ConcreteRole(role_type, interval.toString(), ValueType.String);
	}

	private void processRoleGroup(Definition def, EntityVertex node, DiTreeEntity definition) {
		EntityVertex child = getFirstChildCheck(-1, node, definition, null);
		switch (getMeaning(child)) {
		case ROLE -> {
			checkRoleOperator(child);
			RoleGroup rg = new RoleGroup();
			def.addRoleGroup(rg);
			Role role = makeRole(child, definition);
			rg.addRole(role);
		}
		case FEATURE -> {
			RoleGroup rg = new RoleGroup();
			def.addRoleGroup(rg);
			ConcreteRole role = makeConcreteRole(child, definition);
			rg.addConcreteRole(role);
		}
		case AND -> {
			processRoleGroupAnd(def, child, definition);
		}
		default -> throw new IllegalArgumentException("Unexpected value: " + getMeaning(child));
		}
	}

	private void processRoleGroupAnd(Definition def, EntityVertex node, DiTreeEntity definition) {
		RoleGroup rg = new RoleGroup();
		def.addRoleGroup(rg);
		for (EntityVertex child : definition.successors(node)) {
			switch (getMeaning(child)) {
			case ROLE -> {
				checkRoleOperator(child);
				Role role = makeRole(child, definition);
				rg.addRole(role);
			}
			case FEATURE -> {
				ConcreteRole role = makeConcreteRole(child, definition);
				rg.addConcreteRole(role);
			}
			case INTERVAL_ROLE -> {
				ConcreteRole role = makeIntervalRole(child, definition);
				rg.addConcreteRole(role);
			}
			default -> throw new IllegalArgumentException("Unexpected value: " + getMeaning(child));
			}
		}
	}

}
