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
package dev.ikm.tinkar.reasoner.service;

import java.util.List;

import org.eclipse.collections.api.list.primitive.ImmutableLongList;
import org.eclipse.collections.api.set.primitive.ImmutableLongSet;
import org.eclipse.collections.api.set.primitive.LongSet;

import dev.ikm.tinkar.common.service.TrackingCallable;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculator;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpression;
import dev.ikm.tinkar.terms.PatternFacade;

public interface ReasonerService {

	void init(ViewCalculator viewCalculator, PatternFacade statedAxiomPattern,
			PatternFacade inferredAxiomPattern);

	default String getName() {
		return this.getClass().getSimpleName();
	}

	ViewCalculator getViewCalculator();

	PatternFacade getStatedAxiomPattern();

	PatternFacade getInferredAxiomPattern();

	void extractData(TrackingCallable<?> progressTracker) throws Exception;

	void loadData(TrackingCallable<?> progressTracker) throws Exception;

	void computeInferences(TrackingCallable<?> progressTracker);

	default void computeInferences() {
		computeInferences(new TrackingCallable<Object>() {
			@Override
			protected Object compute() throws Exception {
				return null;
			}
		});
	}

	boolean isIncrementalReady();

	void processIncremental(SemanticEntityVersion update, TrackingCallable<?> progressUpdater);

	default void processIncremental(SemanticEntityVersion update) {
		processIncremental(update, new TrackingCallable<Object>() {
			@Override
			protected Object compute() throws Exception {
				return null;
			}
		});
	}

	void processIncremental(List<Long> deletes, List<SemanticEntityVersion> updates, TrackingCallable<?> progressUpdater);

	default void processIncremental(List<Long> deletes, List<SemanticEntityVersion> updates) {
		this.processIncremental(deletes, updates, new TrackingCallable<Object>() {
			@Override
			protected Object compute() throws Exception {
				return null;
			}
		});
	}

	void buildNecessaryNormalForm(TrackingCallable<?> progressUpdater);

	default void buildNecessaryNormalForm() {
		this.buildNecessaryNormalForm(new TrackingCallable<Object>() {
			@Override
			protected Object compute() throws Exception {
				return null;
			}
		});
	}

	ClassifierResults writeInferredResults(TrackingCallable<?> progressUpdater);

	/**
	 * Writes the results, as {@link #writeInferredResults(TrackingCallable)} does, given which
	 * concepts' inferred results something other than this reasoner may have written since its
	 * last write. A reasoner that knows which of its results changed since then can compare only
	 * those concepts, these, and the ones its last write left as they were: every other concept's
	 * results are then what the view reads (KEC, 2026-12-14; IKE-Network/ike-issues#1478). This one
	 * writes them all.
	 *
	 * @param progressUpdater  where the writing reports its progress
	 * @param writtenElsewhere the concepts whose inferred definitions, parents and children or
	 *                         equivalents the view may now read from a write other than this
	 *                         reasoner's: written since its last write, or, when the view has moved
	 *                         to a later time, between that write's time and the view's
	 * @return what was written
	 */
	default ClassifierResults writeInferredResults(TrackingCallable<?> progressUpdater, LongSet writtenElsewhere) {
		return writeInferredResults(progressUpdater);
	}
	default ClassifierResults writeInferredResults() {
		return writeInferredResults(new TrackingCallable<Object>() {
			@Override
			protected Object compute() throws Exception {
				return null;
			}
		});
	}

	int getConceptCount();

	ImmutableLongList getReasonerConceptSet();

	ImmutableLongSet getEquivalent(long id);

	ImmutableLongSet getParents(long id);

	ImmutableLongSet getChildren(long id);

	LogicalExpression getNecessaryNormalForm(long id);

}
