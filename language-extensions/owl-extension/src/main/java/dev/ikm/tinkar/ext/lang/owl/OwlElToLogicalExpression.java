package dev.ikm.tinkar.ext.lang.owl;

import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.elk.snomed.interval.Interval;
import dev.ikm.elk.snomed.model.Concept;
import dev.ikm.elk.snomed.model.ConcreteRole;
import dev.ikm.elk.snomed.model.ConcreteRoleType;
import dev.ikm.elk.snomed.model.Definition;
import dev.ikm.elk.snomed.model.DefinitionType;
import dev.ikm.elk.snomed.model.Role;
import dev.ikm.elk.snomed.model.RoleGroup;
import dev.ikm.elk.snomed.model.RoleType;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiom;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiom.Atom;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiom.Atom.Connective.And;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiom.Atom.TypedAtom.IntervalRole;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpression;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpressionBuilder;
import dev.ikm.tinkar.terms.ConceptFacade;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

public class OwlElToLogicalExpression {

	@SuppressWarnings("unused")
	private static final Logger LOG = LoggerFactory.getLogger(OwlElToLogicalExpression.class);

	protected LogicalExpressionBuilder builder;

	private Set<ConcreteRoleType> intervalRoleTypes = Set.of();

	public OwlElToLogicalExpression() {
		super();
	}

	public OwlElToLogicalExpression(Set<ConcreteRoleType> intervalRoleTypes) {
		this.intervalRoleTypes = intervalRoleTypes;
	}

	public LogicalExpression build(Definition def) throws Exception {
		builder = new LogicalExpressionBuilder();
		processDefinition(def, false);
		return builder.build();
	}

	private ConceptFacade getConceptFacade(long id) {
		Optional<? extends ConceptFacade> role_type_cf = EntityHandle.get(id).asConcept();
		return role_type_cf.get();
	}

	protected void process(RoleType role_type) {
		List<Atom> exprs = new ArrayList<>();
		for (RoleType sup : role_type.getSuperRoleTypes()) {
			exprs.add(builder.ConceptAxiom(sup.getId()));
		}
		if (role_type.isTransitive())
			exprs.add(builder.ConceptAxiom(KernelConcept.TRANSITIVE_PROPERTY));
		if (role_type.isReflexive())
			exprs.add(builder.ConceptAxiom(KernelConcept.REFLEXIVE_PROPERTY));
		if (role_type.getChained() != null) {
			ImmutableList<ConceptFacade> chain = Lists.immutable.of(getConceptFacade(role_type.getId()),
					getConceptFacade(role_type.getChained().getId()));
			exprs.add(builder.PropertySequenceImplicationAxiom(chain, getConceptFacade(role_type.getId())));
		}
		for (List<RoleType> links : role_type.getChains()) {
			ImmutableList<ConceptFacade> chain = Lists.immutable
					.fromStream(links.stream().map(link -> getConceptFacade(link.getId())));
			exprs.add(builder.PropertySequenceImplicationAxiom(chain, getConceptFacade(role_type.getId())));
		}
		And expr = builder.And(toArray(exprs));
		builder.PropertySet(expr);
	}

	protected void process(ConcreteRoleType role_type) {
		List<Atom> exprs = new ArrayList<>();
		for (ConcreteRoleType sup : role_type.getSuperConcreteRoleTypes()) {
			exprs.add(builder.ConceptAxiom(sup.getId()));
		}
		And expr = builder.And(toArray(exprs));
		builder.DataPropertySet(expr);
	}

	protected void process(Concept con) {
		for (Definition def : con.getDefinitions()) {
			processDefinition(def, false);
		}
		for (Definition def : con.getGciDefinitions()) {
			processDefinition(def, true);
		}
	}

	/**
	 * Writes a concept in its primitive form: one necessary set of every parent and role its
	 * definitions state and, for an attribute, of every parent attribute its property axioms state.
	 * There is no sufficient set, no inclusion set and no property set. A concept written this way
	 * keeps its place under its parents, and nothing is inferred to be under it or equivalent to it.
	 * An attribute written this way is a primitive concept under its parent attributes and no
	 * longer a role: its transitivity, reflexivity and chains are left out.
	 *
	 * @param con              the concept's definitions, or null when its axioms state none
	 * @param roleType         the concept as an attribute, or null when its axioms state none
	 * @param concreteRoleType the concept as a data attribute, or null when its axioms state none
	 * @param attributeParent  the parent to give an attribute whose axioms state no parent, such as
	 *                         one stated only as transitive; empty to write such an attribute as stated
	 * @return whether a necessary set was written; false when the axioms state no parent and no role
	 */
	protected boolean processAsPrimitive(Concept con, RoleType roleType, ConcreteRoleType concreteRoleType,
			OptionalLong attributeParent) {
		Definition necessary = new Definition();
		necessary.setDefinitionType(DefinitionType.SubConcept);
		if (con != null) {
			for (Definition def : con.getDefinitions()) {
				def.getSuperConcepts().forEach(necessary::addSuperConcept);
				def.getUngroupedRoles().forEach(necessary::addUngroupedRole);
				def.getUngroupedConcreteRoles().forEach(necessary::addUngroupedConcreteRole);
				def.getRoleGroups().forEach(necessary::addRoleGroup);
			}
		}
		if (roleType != null) {
			roleType.getSuperRoleTypes().forEach(parent -> necessary.addSuperConcept(new Concept(parent.getId())));
		}
		if (concreteRoleType != null) {
			concreteRoleType.getSuperConcreteRoleTypes().forEach(parent -> necessary.addSuperConcept(new Concept(parent.getId())));
		}
		if (roleType != null && necessary.getSuperConcepts().isEmpty() && attributeParent.isPresent()) {
			necessary.addSuperConcept(new Concept(attributeParent.getAsLong()));
		}
		if (necessary.getSuperConcepts().isEmpty() && necessary.getUngroupedRoles().isEmpty()
				&& necessary.getUngroupedConcreteRoles().isEmpty() && necessary.getRoleGroups().isEmpty()) {
			return false;
		}
		processDefinition(necessary, false);
		return true;
	}

	private Atom[] toArray(List<Atom> exprs) {
		return exprs.toArray(new Atom[exprs.size()]);
	}

	protected void processDefinition(Definition def, boolean gci) {
		List<Atom> exprs = new ArrayList<>();
		for (Concept sup : def.getSuperConcepts()) {
			exprs.add(builder.ConceptAxiom(sup.getId()));
		}
		exprs.addAll(buildRoles(def.getUngroupedRoles()));
		exprs.addAll(buildConcreteRoles(def.getUngroupedConcreteRoles()));
		for (RoleGroup rg : def.getRoleGroups()) {
			List<Atom> roles = buildRoles(rg.getRoles());
			roles.addAll(buildConcreteRoles(rg.getConcreteRoles()));
			exprs.add(builder.SomeRole(KernelConcept.ROLE_GROUP, builder.And(toArray(roles))));
		}
		And expr = builder.And(toArray(exprs));
		if (gci) {
			builder.InclusionSet(expr);
		} else {
			switch (def.getDefinitionType()) {
			case EquivalentConcept -> builder.SufficientSet(expr);
			case SubConcept -> builder.NecessarySet(expr);
			}
		}
	}

	private List<Atom> buildRoles(Set<Role> roles) {
		List<LogicalAxiom.Atom> exprs = new ArrayList<>();
		for (Role role : roles) {
			exprs.add(builder.SomeRole(getConceptFacade(role.getRoleType().getId()),
					builder.ConceptAxiom(role.getConcept().getId())));
		}
		return exprs;
	}

	private List<Atom> buildConcreteRoles(Set<ConcreteRole> roles) {
		List<LogicalAxiom.Atom> exprs = new ArrayList<>();
		for (ConcreteRole role : roles) {
			if (intervalRoleTypes.contains(role.getConcreteRoleType())) {
				Interval interval = Interval.fromString(role.getValue());
				IntervalRole interval_role = builder.IntervalRole(getConceptFacade(role.getConcreteRoleType().getId()),
						interval.getLowerBound(), interval.isLowerOpen(), interval.getUpperBound(),
						interval.isUpperOpen(), getConceptFacade(interval.getUnitOfMeasure().getId()));
				exprs.add(interval_role);
			} else {
				Object value = switch (role.getValueType()) {
				case Boolean -> Boolean.parseBoolean(role.getValue());
				case Decimal -> new BigDecimal(role.getValue());
				case Double -> Double.parseDouble(role.getValue());
				case Float -> Float.parseFloat(role.getValue());
				case Integer -> Integer.parseInt(role.getValue());
				case Long -> Long.parseLong(role.getValue());
				case String -> role.getValue();
				};
				exprs.add(builder.FeatureAxiom(getConceptFacade(role.getConcreteRoleType().getId()),
						KernelConcept.EQUAL_TO, value));
			}
		}
		return exprs;
	}

}
