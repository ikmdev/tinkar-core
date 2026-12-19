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

import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.CancellationException;
import java.util.List;
import java.util.Set;

import dev.ikm.tinkar.common.service.TrackingCallable;
import org.eclipse.collections.api.factory.primitive.LongObjectMaps;
import org.eclipse.collections.api.factory.primitive.LongSets;
import org.eclipse.collections.api.list.primitive.ImmutableLongList;
import org.eclipse.collections.api.list.primitive.MutableLongList;
import org.eclipse.collections.api.set.ImmutableSet;
import org.eclipse.collections.api.set.primitive.LongSet;
import org.eclipse.collections.api.factory.primitive.LongLists;
import org.eclipse.collections.api.map.primitive.MutableLongObjectMap;
import org.eclipse.collections.api.set.primitive.ImmutableLongSet;
import org.eclipse.collections.api.set.primitive.MutableLongSet;
import org.eclipse.collections.api.set.primitive.MutableLongSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.ikm.elk.snomed.NecessaryNormalFormBuilder;
import dev.ikm.elk.snomed.SnomedIsa;
import dev.ikm.elk.snomed.SnomedOntology;
import dev.ikm.elk.snomed.SnomedOntologyReasoner;
import dev.ikm.elk.snomed.model.Concept;
import dev.ikm.elk.snomed.model.RoleType;
import dev.ikm.elk.snomed.model.Definition;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.coordinate.view.ViewCoordinateRecord;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculator;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpression;
import dev.ikm.tinkar.ext.lang.owl.OwlElToLogicalExpression;
import dev.ikm.tinkar.reasoner.service.ClassifierResults;
import dev.ikm.tinkar.reasoner.service.InferredResultsWriter;
import dev.ikm.tinkar.reasoner.service.ReasonerServiceBase;
import dev.ikm.tinkar.reasoner.service.UnsupportedReasonerProcessIncremental;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.PatternFacade;

/**
 * The reasoner service that classifies with ELK: it reads the stated definitions a view reads into
 * a model ({@link ElkSnomedDataBuilder}), classifies them in full or incrementally, builds each
 * concept's necessary normal form, and writes the results as inferred definitions and inferred
 * navigation.
 */
public class ElkSnomedReasonerService extends ReasonerServiceBase {

	private static final Logger LOG = LoggerFactory.getLogger(ElkSnomedReasonerService.class);

	protected ElkSnomedData data;

	protected ElkSnomedDataBuilder builder;

	protected SnomedOntology ontology;

	protected SnomedOntologyReasoner reasoner;

	protected NecessaryNormalFormBuilder nnfb;

	/**
	 * The classified taxonomy the necessary normal form was built from: every concept's direct
	 * parents, and their inverse, the direct children. The writer asks for both for every concept,
	 * and asking ELK costs a query each (an IRI built and parsed per class, and ELK's
	 * incompleteness check), about half the writer's time on a knowledge base of millions of
	 * concepts; these are the same sets, already computed. Null whenever the reasoner has changed
	 * since, so a query then goes to the reasoner.
	 */
	private volatile SnomedIsa taxonomy;

	/**
	 * The concepts whose stated definitions incremental updates have changed since the necessary
	 * normal form was last built, which the next build brings up to date alone
	 * (IKE-Network/ike-issues#1478). Null when the next build is a full one: before the first, and
	 * after a new load or a full classification.
	 */
	private MutableLongSet editedSinceNormalForm;

	/** The role hierarchy the necessary normal form was built with. */
	private MutableLongObjectMap<MutableLongSet> normalFormRoleHierarchy;

	/** How many concepts the last build of the necessary normal form generated a normal form for. */
	private long normalFormsGenerated;

	/**
	 * The concepts whose results may differ from those the last write left: whose necessary normal
	 * form was generated again, or whose parents or children changed, since. Null when the next
	 * write is to compare every concept's results: before the first, and after a new load, a full
	 * classification, or a full build of the necessary normal form (IKE-Network/ike-issues#1478).
	 */
	private MutableLongSet resultsChangedSinceWrite;

	/**
	 * The builder whose changes {@link #resultsChangedSinceWrite} follows. A subclass that builds
	 * the necessary normal form its own way makes another, and every write then compares all.
	 */
	private NecessaryNormalFormBuilder accountedBuilder;

	/** What the last write left; null when there is none to build on. */
	private LastWrite lastWrite;

	/** How many concepts' results the last write compared. */
	private long resultsCompared;

	/**
	 * What a write left.
	 *
	 * @param view           the view it wrote at
	 * @param equivalentSets the classes of equivalent concepts it found
	 * @param leftAtMoment   the concepts whose results it left as they were, a form being already
	 *                       there at the moment, which the view may still read
	 */
	private record LastWrite(ViewCoordinateRecord view, ImmutableSet<ImmutableLongList> equivalentSets,
			LongSet leftAtMoment) {
	}

	@Override
	public String getName() {
		return "Elk Snomed Reasoner";
	}

	@Override
	public void init(ViewCalculator viewCalculator, PatternFacade statedAxiomPattern,
			PatternFacade inferredAxiomPattern) {
		super.init(viewCalculator, statedAxiomPattern, inferredAxiomPattern);
		this.data = null;
		this.builder = null;
		this.ontology = null;
		this.reasoner = null;
		this.nnfb = null;
		resetRoleHierarchy();
		this.taxonomy = null;
		this.editedSinceNormalForm = null;
		this.resultsChangedSinceWrite = null;
		this.lastWrite = null;
	}

	@Override
	public void extractData(TrackingCallable<?> progressTracker) throws Exception {
		data = new ElkSnomedData();
		builder = new ElkSnomedDataBuilder(viewCalculator, statedAxiomPattern, data);
		builder.setProgressUpdater(progressTracker);
		builder.build();
	};

	@Override
	public void loadData(TrackingCallable<?> progressTracker) throws Exception {
		LOG.info("Create ontology");
		ontology = new SnomedOntology(data.getConcepts(), data.getRoleTypes(), List.of());
		nameBottom(ontology);
		LOG.info("Create reasoner");
		// createUninitialized rather than create: this has to hold the reasoner before the
		// classification starts, or there is nothing to interrupt while it runs. It also keeps
		// the pipeline's phases honest — the classification now happens in computeInferences,
		// which is what the caller reports it as.
		reasoner = SnomedOntologyReasoner.createUninitialized(ontology);
		taxonomy = null;
		editedSinceNormalForm = null;
		resultsChangedSinceWrite = null;
	}

	@Override
	public void computeInferences(TrackingCallable<?> progressTracker) {
		LOG.info("Compute inferences");
		resetRoleHierarchy();
		taxonomy = null;
		editedSinceNormalForm = null;
		resultsChangedSinceWrite = null;
		try (CancelWatcher ignored = new CancelWatcher(progressTracker, reasoner)) {
			reasoner.computeInferences();
		} catch (RuntimeException e) {
			// An interrupted ELK run throws ElkInterruptedException, which SnomedOntologyReasoner
			// wraps in a plain RuntimeException. When a cancel was requested that is the cancel
			// taking effect, not a failure — report it as one so callers can tell the two apart.
			if (isCancelled(progressTracker)) {
				CancellationException cancelled =
						new CancellationException("Reasoner classification was cancelled");
				cancelled.initCause(e);
				throw cancelled;
			}
			throw e;
		}
		if (isCancelled(progressTracker)) {
			// Covers a cancel that lands just as ELK finishes, after its last interrupt check:
			// the classification completed but was not wanted, so do not go on to write it.
			throw new CancellationException("Reasoner classification was cancelled");
		}
	}

	private static boolean isCancelled(TrackingCallable<?> progressTracker) {
		return progressTracker != null && progressTracker.isCancelled();
	}

	/**
	 * Interrupts the reasoner when the caller cancels.
	 *
	 * <p>A poller rather than a callback because the thread that starts the classification is
	 * blocked inside ELK until it finishes, so it cannot notice a cancel itself, and
	 * {@link TrackingCallable} offers no completion hook to hang one on.
	 *
	 * <p>The poll interval is coarse on purpose: cancelling a classification that runs for
	 * minutes does not need sub-second latency, and a tight loop would burn a core for the
	 * duration of every run, cancelled or not.
	 */
	private static final class CancelWatcher implements AutoCloseable {

		private static final long POLL_INTERVAL_MS = 250L;

		private final Thread watcher;
		private volatile boolean stopped;

		private CancelWatcher(TrackingCallable<?> progressTracker, SnomedOntologyReasoner reasoner) {
			if (progressTracker == null) {
				this.watcher = null;
				return;
			}
			this.watcher = new Thread(() -> {
				boolean announced = false;
				while (!stopped) {
					if (progressTracker.isCancelled()) {
						if (!announced) {
							LOG.info("Cancel requested — interrupting the reasoner");
							announced = true;
						}
						// Every poll, not once: until computeInferences() has created ELK's
						// reasoner, interrupt() has nothing to act on. A cancel that arrived
						// before that — while data was still loading — would otherwise be dropped
						// and the whole classification would run before the cancel took effect.
						reasoner.interrupt();
					}
					try {
						Thread.sleep(POLL_INTERVAL_MS);
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
						return;
					}
				}
			}, "elk-cancel-watcher");
			this.watcher.setDaemon(true);
			this.watcher.start();
		}

		@Override
		public void close() {
			stopped = true;
			if (watcher != null) {
				watcher.interrupt();
			}
		}
	}

	@Override
	public boolean isIncrementalReady() {
		return reasoner != null;
	}

	@Override
	public void processIncremental(SemanticEntityVersion update, TrackingCallable<?> progressUpdater) {
		processIncremental(List.of(), List.of(update), new TrackingCallable<Object>() {
			@Override
			protected Object compute() throws Exception {
				return null;
			}
		});
	}

	/**
	 * Applies changes to the model the reasoner holds, and classifies incrementally: each concept to
	 * delete is taken out, and each edited stated definition replaces its concept's definitions. An
	 * edited definition that is not ubiquitous data is passed over, as a full load leaves it unread
	 * ({@link ElkSnomedDataBuilder}).
	 *
	 * @param deletes         the nids of the concepts to take out of the model
	 * @param updates         the edited stated definitions
	 * @param progressUpdater the task the run reports to
	 * @throws UnsupportedReasonerProcessIncremental when the incremental path does not take a
	 *                                               change; the caller then classifies in full
	 */
	@Override
	public void processIncremental(List<Long> deletes, List<SemanticEntityVersion> updates, TrackingCallable<?> progressUpdater) {
		taxonomy = null;
		for (long delete : deletes) {
			List<Set<Definition>> before = definitionsOf(data.getConcept(delete));
			Concept concept = builder.processDelete(delete);
			if (concept != null) {
				reasoner.processDelete(concept);
				noteIfEdited(concept, before);
			} else {
				LOG.error("No entity for: " + delete + " " + PrimitiveData.text(delete));
			}
		}
		for (SemanticEntityVersion update : updates) {
			List<Set<Definition>> before = definitionsOf(data.getConcept(update.referencedComponentNid()));
			Concept concept = builder.processUpdate(update);
			if (concept == null) {
				continue;	// not ubiquitous data: the loader left it unread, and the model is as it was
			}
			ontology.addConcept(concept);
			reasoner.processUpdate(concept);
			noteIfEdited(concept, before);
		}
		addRoleTypesNewToTheOntology();
		data.initializeReasonerConceptSet();
		resetRoleHierarchy();
		try {
			reasoner.flush();
		} catch (Exception ex) {
			LOG.error(ex.getMessage());
			editedSinceNormalForm = null;
			throw new UnsupportedReasonerProcessIncremental(ex);
		}
	}

	/**
	 * Adds to the ontology each role type the updates made: a definition that names a concept as a
	 * role no definition named before makes it a role type in the data alone. The ontology's role
	 * types are those the role hierarchy is read for, so with it added the hierarchy differs from
	 * the one the normal form was built with, and the normal form is built in full; left out, the
	 * normal form looks up a role it was never given (pizza, 2025-06-27T13:30; IKE-Network/ike-issues#1478).
	 */
	private void addRoleTypesNewToTheOntology() {
		for (RoleType roleType : data.getRoleTypes()) {
			if (ontology.getRoleType(roleType.getId()) == null) {
				LOG.info("Role type new at this update: " + PrimitiveData.text(roleType.getId()));
				ontology.addRoleType(roleType);
			}
		}
	}

	/**
	 * Notes a concept whose stated definitions the update changed. An update can hand the reasoner
	 * a definition as it was: Komet's edits include every concept something was written on, and
	 * writing a child changes its parent. Such a concept's normal form, and those made from it, stay
	 * as they are.
	 */
	private void noteIfEdited(Concept concept, List<Set<Definition>> before) {
		if (editedSinceNormalForm != null && !definitionsOf(concept).equals(before)) {
			editedSinceNormalForm.add(concept.getId());
		}
	}

	/** A concept's stated definitions and general concept inclusions; null for no concept. */
	private static List<Set<Definition>> definitionsOf(Concept concept) {
		if (concept == null) {
			return null;
		}
		return List.of(Set.copyOf(concept.getDefinitions()), Set.copyOf(concept.getGciDefinitions()));
	}

	/**
	 * Builds the necessary normal form of every concept. After incremental updates to a model whose
	 * normal form was built, and with the role hierarchy unchanged, it generates again only the
	 * normal forms the updates can have changed (KEC, 2026-12-14; IKE-Network/ike-issues#1478):
	 * see {@link NecessaryNormalFormBuilder#update}. Otherwise it generates them all.
	 */
	@Override
	public void buildNecessaryNormalForm(TrackingCallable<?> progressUpdater) {
		MutableLongObjectMap<MutableLongSet> superRoleTypes = reasoner.getSuperRoleTypes(false);
		// The parents of only the concepts whose parents can have changed since the normal forms
		// were last built, as ELK's taxonomy named them, or null when that is not known (KEC,
		// 2026-12-15). Taken at every build, so the next one answers for the changes after it.
		MutableLongObjectMap<MutableLongSet> changedParents = reasoner.takeSuperConceptsChanged();

		if (nnfb != null && editedSinceNormalForm != null && superRoleTypes.equals(normalFormRoleHierarchy)) {
			// The builder keeps every concept's parents; a concept not keyed keeps its own.
			MutableLongSet generated = nnfb.update(
					changedParents != null ? changedParents : reasoner.getSuperConcepts(), editedSinceNormalForm);
			if (generated != null) {
				if (changedParents != null && Boolean.getBoolean(VERIFY_SUPER_CONCEPTS)) {
					verifyKeptSuperConcepts(changedParents.size());
				}
				normalFormsGenerated = generated.size();
				editedSinceNormalForm = LongSets.mutable.empty();
				if (resultsChangedSinceWrite != null && accountedBuilder == nnfb) {
					resultsChangedSinceWrite.addAll(generated);
					resultsChangedSinceWrite.addAll(nnfb.getTaxonomyChanged());
				} else {
					resultsChangedSinceWrite = null;
				}
				useTaxonomyOf(nnfb);
				return;
			}
			LOG.info("The necessary normal form cannot be brought up to date with the edits alone; building it in full");
		}

		MutableLongObjectMap<MutableLongSet> superConcepts = reasoner.getSuperConcepts();
		logMissingReasonerConcepts(superConcepts);
		nnfb = NecessaryNormalFormBuilder.create(ontology, superConcepts, superRoleTypes,
			KernelConcept.ROOT_VERTEX.nid(), 
			(int workDone, int max) -> progressUpdater.updateProgress(workDone, max));
		nnfb.generate();
		normalFormsGenerated = nnfb.getConcepts().size();
		normalFormRoleHierarchy = superRoleTypes;
		editedSinceNormalForm = LongSets.mutable.empty();
		resultsChangedSinceWrite = null;
		accountedBuilder = nnfb;
		useTaxonomyOf(nnfb);
	}

	/**
	 * How many concepts the last build of the necessary normal form generated a normal form for:
	 * every concept after a full build, fewer when it brought an earlier one up to date.
	 *
	 * @return the count
	 */
	public long normalFormsGenerated() {
		return normalFormsGenerated;
	}

	@Override
	public ClassifierResults writeInferredResults(TrackingCallable<?> progressUpdater) {
		return writeInferredResults(progressUpdater, null);
	}

	/**
	 * Writes the results. After incremental changes to a model whose results were written at this
	 * view, or at it at an earlier time, it compares only the concepts whose results can differ
	 * from what the view reads (KEC, 2026-12-14; IKE-Network/ike-issues#1478): those whose
	 * necessary normal form was generated again or whose parents or children changed; those whose
	 * results were written elsewhere; those whose results the last write left at its moment; and
	 * every concept that was, or is now, equivalent to one of these. Every other concept's results
	 * are the reasoner's and the last write's, and the view still reads them. Otherwise, and when
	 * the caller cannot say what was written elsewhere, it compares every concept's.
	 */
	@Override
	public ClassifierResults writeInferredResults(TrackingCallable<?> progressUpdater, LongSet writtenElsewhere) {
		MutableLongSet concepts = writtenElsewhere == null ? null : resultsThatCanDiffer(writtenElsewhere);
		LastWrite before = lastWrite;
		lastWrite = null;
		resultsChangedSinceWrite = null;
		InferredResultsWriter writer = new InferredResultsWriter(this, progressUpdater);
		ClassifierResults results;
		if (concepts == null) {
			results = writer.write();
			resultsCompared = getReasonerConceptSet().size();
		} else {
			Set<ImmutableLongList> elsewhere = new HashSet<>();
			before.equivalentSets().forEach(set -> {
				if (set.noneSatisfy(concepts::contains)) {
					elsewhere.add(set);
				}
			});
			results = writer.write(concepts, elsewhere);
			resultsCompared = concepts.size();
		}
		MutableLongSet leftAtMoment = LongSets.mutable.empty();
		results.getFormsAtMoment().forEach(form -> leftAtMoment.add(form.conceptNid()));
		lastWrite = new LastWrite(viewCalculator.viewCoordinateRecord(), results.getEquivalentSets(), leftAtMoment);
		if (nnfb != null && nnfb == accountedBuilder && taxonomy != null && editedSinceNormalForm != null
				&& editedSinceNormalForm.isEmpty()) {
			resultsChangedSinceWrite = LongSets.mutable.empty();
		}
		return results;
	}

	/**
	 * How many concepts' results the last write compared with what the view read: every
	 * classified concept's, or only those whose results could differ.
	 *
	 * @return the count
	 */
	public long resultsCompared() {
		return resultsCompared;
	}

	/**
	 * The concepts whose results the next write is to compare, or null for every concept's: when
	 * the model or its necessary normal form changed in a way not followed, or the view is not the
	 * last write's at the same or a later time.
	 */
	private MutableLongSet resultsThatCanDiffer(LongSet writtenElsewhere) {
		LastWrite last = lastWrite;
		if (last == null || resultsChangedSinceWrite == null || nnfb == null || nnfb != accountedBuilder
				|| taxonomy == null || editedSinceNormalForm == null || editedSinceNormalForm.notEmpty()) {
			return null;
		}
		ViewCoordinateRecord now = viewCalculator.viewCoordinateRecord();
		long time = now.stampCoordinate().stampPosition().time();
		if (time < last.view().stampCoordinate().stampPosition().time()
				|| !last.view().withStampCoordinate(last.view().stampCoordinate().withStampPositionTime(time)).equals(now)) {
			LOG.info("The view is not the last write's at a later time; comparing every concept's results");
			return null;
		}
		MutableLongSet concepts = LongSets.mutable.withAll(resultsChangedSinceWrite);
		concepts.addAll(writtenElsewhere);
		concepts.addAll(last.leftAtMoment());
		// A concept's equivalents change with its own subsumers or those of an equivalent: with
		// every class it was in or is now in, the classes of all whose results can differ.
		MutableLongObjectMap<ImmutableLongList> classBefore = LongObjectMaps.mutable.empty();
		last.equivalentSets().forEach(set -> set.forEach(nid -> classBefore.put(nid, set)));
		MutableLongList work = LongLists.mutable.withAll(concepts);
		while (work.notEmpty()) {
			long nid = work.removeAtIndex(work.size() - 1);
			ImmutableLongList was = classBefore.get(nid);
			if (was != null) {
				was.forEach(other -> {
					if (concepts.add(other)) {
						work.add(other);
					}
				});
			}
			ImmutableLongSet is = getEquivalent(nid);
			if (is != null) {
				is.forEach(other -> {
					if (concepts.add(other)) {
						work.add(other);
					}
				});
			}
		}
		return concepts;
	}

	/**
	 * Answers parents and children from the taxonomy this builder was made from, which must be
	 * the reasoner's current direct super concepts of every concept.
	 */
	protected void useTaxonomyOf(NecessaryNormalFormBuilder builder) {
		taxonomy = builder.getIsa();
	}

	/**
	 * The system property that has every normal form update from the changed parents alone check
	 * the parents the builder keeps against every concept's, as the reasoner gives them, and fail
	 * on any difference: {@code -Dike.reasoner.verifySuperConcepts=true}. For proving the change of
	 * 2026-12-15 on real content; it costs a whole pass at every update.
	 */
	public static final String VERIFY_SUPER_CONCEPTS = "ike.reasoner.verifySuperConcepts";

	/**
	 * Checks the parents the normal form builder keeps against every concept's direct super
	 * concepts, placed as the builder places them (under the root when they have none).
	 *
	 * @param asked the concepts whose parents were asked for at this update
	 * @throws IllegalStateException when any concept's differ
	 */
	private void verifyKeptSuperConcepts(int asked) {
		long root = KernelConcept.ROOT_VERTEX.nid();
		SnomedIsa isa = nnfb.getIsa();
		MutableLongObjectMap<MutableLongSet> all = reasoner.getSuperConcepts();
		int[] differ = { 0 };
		StringBuilder sample = new StringBuilder();
		all.forEachKeyValue((id, parents) -> {
			if (id != root && parents.isEmpty())
				parents.add(root);
			ImmutableLongSet kept = isa.getParents(id);
			if (!kept.equals(parents)) {
				if (differ[0]++ < 10)
					sample.append(sample.isEmpty() ? "" : "; ").append(PrimitiveData.text(id)).append(": kept ")
							.append(kept).append(", reasoner ").append(parents);
			}
		});
		if (differ[0] > 0)
			throw new IllegalStateException("The kept parents of " + differ[0] + " of " + all.size()
					+ " concepts differ from the reasoner's: " + sample);
		// A warning so that it shows in a build's log, where only warnings are printed; only with the switch.
		LOG.warn("{}: the kept parents of all {} concepts are the reasoner's ({} asked for at this update)",
				VERIFY_SUPER_CONCEPTS, all.size(), asked);
	}

	private void logMissingReasonerConcepts(MutableLongObjectMap<MutableLongSet> superConcepts) {
		ImmutableLongList conceptSet = data.getReasonerConceptSet();
		int missingCount = 0;
		StringBuilder sample = new StringBuilder();
		int sampleLimit = 10;
		for (long nid : conceptSet.toArray()) {
			if (!superConcepts.containsKey((long) nid)) {
				if (missingCount < sampleLimit) {
					if (sample.length() > 0) {
						sample.append(", ");
					}
					sample.append(nid).append(":").append(PrimitiveData.text(nid));
				}
				missingCount++;
			}
		}
		LOG.info("Reasoner concept set size={}, superConcepts map size={}, missing from map={}",
				conceptSet.size(), superConcepts.size(), missingCount);
		if (missingCount > 0) {
			LOG.info("Sample missing concepts: {}", sample);
		}
	}

	// Helper method to convert boxed collections to primitive
	private MutableLongObjectMap<MutableLongSet> convertToLongMap(HashMap<Long, Set<Long>> source) {
		MutableLongObjectMap<MutableLongSet> result = LongObjectMaps.mutable.withInitialCapacity(source.size());
		source.forEach((key, values) -> {
			MutableLongSet primitiveValues = LongSets.mutable.withInitialCapacity(values.size());
			values.forEach(primitiveValues::add);
			result.put(key, primitiveValues);
		});
		return result;
	}

	@Override
	public int getConceptCount() {
		return data.getActiveConceptCount();
	}

	@Override
	public ImmutableLongList getReasonerConceptSet() {
		return data.getReasonerConceptSet();
	}

	/**
	 * The reasoner's concept ids are nids, as longs; nothing narrows them (a 64-bit store's nids
	 * do not fit an int, IKE-Network/ike-issues#1258).
	 */
	protected ImmutableLongSet toLongSet(MutableLongSet classes) {
		if (classes == null)
			return null;
		return classes.toImmutable();
	}

	@Override
	public ImmutableLongSet getEquivalent(long id) {
		MutableLongSet eqs = reasoner.getEquivalentConcepts(id);
		return toLongSet(eqs);
	}

	/**
	 * A concept's direct parents; for a role type, its direct super-roles in the classified role
	 * hierarchy, which also holds what property chains entail (with a reflexive role, R ∘ S ⊑ H
	 * makes R a kind of H). A role's concept is classified only from the super-roles it is stated
	 * with, so it is the answer only for a role directly under the top role.
	 */
	@Override
	public ImmutableLongSet getParents(long id) {
		MutableLongSet superRoles = directSuperRoles().get(id);
		if (superRoles != null && superRoles.notEmpty()) {
			return toLongSet(superRoles);
		}
		return conceptParents(id);
	}

	/**
	 * A concept's direct children; for a role type, its direct sub-roles in the classified role
	 * hierarchy, with any concept that is not a role beneath the role's concept.
	 */
	@Override
	public ImmutableLongSet getChildren(long id) {
		ImmutableLongSet subs = conceptChildren(id);
		if (!directSuperRoles().containsKey(id)) {
			return subs;
		}
		MutableLongSet children = LongSets.mutable.empty();
		if (subs != null) {
			subs.forEach(sub -> {
				if (!directSuperRoles().containsKey(sub)) {
					children.add(sub);
				}
			});
		}
		subRoles().getIfAbsent(id, LongSets.mutable::empty).forEach(children::add);
		return toLongSet(children);
	}

	/**
	 * Names the starter set's bottom concept, Nothing, to the ontology, when the store has it: a
	 * reference to it is owl:Nothing, and an unsatisfiable concept is placed where it is stated.
	 * Asked by public id, as a Rocks store cannot give a nid to a concept it does not hold.
	 *
	 * @param ontology the ontology about to be classified
	 */
	protected static void nameBottom(SnomedOntology ontology) {
		if (PrimitiveData.get().hasPublicId(KernelConcept.BOTTOM.publicId())) {
			ontology.setBottomConceptId(KernelConcept.BOTTOM.nid());
		}
	}

	/** A concept's direct parents in the classified concept hierarchy. */
	protected ImmutableLongSet conceptParents(long id) {
		SnomedIsa isa = taxonomy;
		if (isa == null) {
			return toLongSet(reasoner.getSuperConcepts(id));
		}
		// Keyed by every concept of the ontology, as the reasoner's answer is null for any other.
		MutableLongSet parents = isa.getParentsMap().get(id);
		return parents == null ? null : parents.toImmutable();
	}

	/** A concept's direct children in the classified concept hierarchy. */
	protected ImmutableLongSet conceptChildren(long id) {
		SnomedIsa isa = taxonomy;
		if (isa == null) {
			return toLongSet(reasoner.getSubConcepts(id));
		}
		if (!isa.getParentsMap().containsKey(id)) {
			return null;
		}
		// ELK's direct sub classes of a class are exactly the classes it is a direct super class
		// of, so the inverse of the parents holds them; a concept with none has no entry.
		MutableLongSet children = isa.getChildrenMap().get(id);
		return children == null ? LongSets.immutable.empty() : children.toImmutable();
	}

	/** Each role type's direct super-roles in the classified role hierarchy. */
	protected MutableLongObjectMap<MutableLongSet> classifiedSuperRoles() {
		return reasoner.getSuperRoleTypes(true);
	}

	private MutableLongObjectMap<MutableLongSet> directSuperRoles;
	private MutableLongObjectMap<MutableLongSet> subRoles;

	/** Forgets the role hierarchy read from an earlier classification. */
	protected synchronized void resetRoleHierarchy() {
		directSuperRoles = null;
		subRoles = null;
	}

	private synchronized MutableLongObjectMap<MutableLongSet> directSuperRoles() {
		if (directSuperRoles == null) {
			directSuperRoles = classifiedSuperRoles();
		}
		return directSuperRoles;
	}

	/** Each role type's direct sub-roles, inverted from the classified role hierarchy once. */
	private synchronized MutableLongObjectMap<MutableLongSet> subRoles() {
		if (subRoles == null) {
			subRoles = LongObjectMaps.mutable.empty();
			directSuperRoles().forEachKeyValue((role, superRoles) -> superRoles
					.forEach(superRole -> subRoles.getIfAbsentPut(superRole, LongSets.mutable::empty).add(role)));
		}
		return subRoles;
	}

	@Override
	public LogicalExpression getNecessaryNormalForm(long id) {
		Definition def = nnfb.getNecessaryNormalForm(id);
		if (def == null)
			return null;
		OwlElToLogicalExpression leb = new OwlElToLogicalExpression(data.getIntervalRoleTypes());
		try {
			LogicalExpression nnf = leb.build(def);
			return nnf;
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

}
