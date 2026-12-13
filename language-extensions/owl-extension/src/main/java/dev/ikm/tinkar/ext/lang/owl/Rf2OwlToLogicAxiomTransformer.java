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
package dev.ikm.tinkar.ext.lang.owl;


import dev.ikm.tinkar.common.service.TinkExecutor;
import dev.ikm.tinkar.common.service.TrackingCallable;
import dev.ikm.tinkar.common.util.time.Stopwatch;
import dev.ikm.tinkar.coordinate.logic.PremiseType;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.StampEntity;
import dev.ikm.tinkar.entity.transaction.Transaction;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.PatternFacade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

public class Rf2OwlToLogicAxiomTransformer extends TrackingCallable<Void> {
    private static final Logger LOG = LoggerFactory.getLogger(Rf2OwlToLogicAxiomTransformer.class);
    final int transformSize = 10240;
    private final Transaction transaction;

    private final PatternFacade rf2OwlPattern;
    private final PatternFacade logicalAxiomPattern;
    private long authorNid = KernelConcept.USER.nid();
    private long moduleNid = Integer.MAX_VALUE;
    private long pathNid = Integer.MAX_VALUE;

    public Rf2OwlToLogicAxiomTransformer(Transaction transaction,
                                         PatternFacade rf2OwlPattern,
                                         PatternFacade logicalAxiomPattern) {
        super(false, true);
        this.transaction = transaction;
        this.rf2OwlPattern = rf2OwlPattern;
        this.logicalAxiomPattern = logicalAxiomPattern;
        updateTitle("Converting RF2 OWL to expressions");
    }

    public Rf2OwlToLogicAxiomTransformer(Transaction transaction,
                                         PatternFacade rf2OwlPattern,
                                         PatternFacade logicalAxiomPattern,
                                         long authorNid, long moduleNid, long pathNid) {
        this(transaction, rf2OwlPattern, logicalAxiomPattern);
        this.authorNid = authorNid;
        this.moduleNid = moduleNid;
        this.pathNid = pathNid;
    }

    /**
     * Transforms only the concepts a predicate accepts: those an import wrote OWL axioms for.
     * Transforming every concept after a layered import rewrites the stated axioms of the
     * layers beneath it under the import's author, a new version on each.
     *
     * @param concepts which concepts to transform, by nid
     */
    public Rf2OwlToLogicAxiomTransformer(Transaction transaction,
                                         PatternFacade rf2OwlPattern,
                                         PatternFacade logicalAxiomPattern,
                                         long authorNid, long moduleNid, long pathNid,
                                         java.util.function.LongPredicate concepts) {
        this(transaction, rf2OwlPattern, logicalAxiomPattern, authorNid, moduleNid, pathNid);
        this.concepts = concepts;
    }

    /**
     * Transforms only the concepts a predicate accepts, and of their OWL versions only those whose
     * STAMP another accepts: the versions an import wrote. A concept the import merged with a
     * concept of a layer beneath also carries that layer's OWL history, already transformed by the
     * layer's own import; transformed again, each version would be a second one at the layer's
     * own time on the same path.
     *
     * @param concepts which concepts to transform, by nid
     * @param sources  which of their OWL versions, by STAMP, to transform
     */
    public Rf2OwlToLogicAxiomTransformer(Transaction transaction,
                                         PatternFacade rf2OwlPattern,
                                         PatternFacade logicalAxiomPattern,
                                         long authorNid, long moduleNid, long pathNid,
                                         java.util.function.LongPredicate concepts,
                                         java.util.function.Predicate<StampEntity<?>> sources) {
        this(transaction, rf2OwlPattern, logicalAxiomPattern, authorNid, moduleNid, pathNid, concepts);
        this.sources = sources;
    }

    private java.util.function.LongPredicate concepts = nid -> true;
    private java.util.OptionalLong retiredAttributeParent = java.util.OptionalLong.empty();

    /**
     * Names the parent of a retired attribute whose axioms state no parent, such as one the source
     * stated only as transitive: the source's own root of its object attributes. Without it such
     * an attribute's stated definition is written as stated.
     *
     * @param parentNid the parent concept
     * @return this transformer
     */
    public Rf2OwlToLogicAxiomTransformer retiredAttributeParent(long parentNid) {
        this.retiredAttributeParent = java.util.OptionalLong.of(parentNid);
        return this;
    }
    private java.util.function.Predicate<StampEntity<?>> sources = stamp -> true;

    @Override
    protected Void compute() throws Exception {
        Stopwatch stopwatch = new Stopwatch();
        updateMessage("Computing stated OWL expressions...");
        LOG.info("Computing stated OWL expressions...");
        addToTotalWork(4);
        completedUnitOfWork();
        updateMessage("Transforming stated OWL RF2 expressions...");
        List<TransformationGroup> statedTransformList = new ArrayList<>();
        AtomicInteger count = new AtomicInteger();
        long rf2OwlPatternNid = rf2OwlPattern.nid();

        EntityService.get().beginLoadPhase();
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            List<OwlToLogicAxiomTransformerAndWriter> writers = new ArrayList<>();

            EntityService.get().forEachConceptEntity(concept -> {
                long conceptNid = concept.nid();
                if (!concepts.test(conceptNid)) {
                    return;
                }
                long[] semanticNids = EntityService.get().semanticsForComponentOfPattern(conceptNid, rf2OwlPatternNid)
                        .mapToLong(SemanticEntity::nid).toArray();
                if (semanticNids != null) {
                    if (semanticNids.length > 0) {
                        TransformationGroup tg = new TransformationGroup(conceptNid, semanticNids, PremiseType.STATED);
                        statedTransformList.add(tg);
                        count.incrementAndGet();
                    }
                }
                if (statedTransformList.size() == transformSize) {
                    List<TransformationGroup> listForTask = List.copyOf(statedTransformList);
                    OwlToLogicAxiomTransformerAndWriter transformer = new OwlToLogicAxiomTransformerAndWriter(
                            transaction, listForTask, logicalAxiomPattern.nid(), authorNid, moduleNid, pathNid, sources);
                    retiredAttributeParent.ifPresent(transformer::retiredAttributeParent);
                    tasks.add(transformer);
                    writers.add(transformer);
                    statedTransformList.clear();
                }
            });

            // pickup any items remaining in the list.
            if (!statedTransformList.isEmpty()) {
                OwlToLogicAxiomTransformerAndWriter remainingStatedtransformer = new OwlToLogicAxiomTransformerAndWriter(
                        transaction, statedTransformList, logicalAxiomPattern.nid(), authorNid, moduleNid, pathNid, sources);
                retiredAttributeParent.ifPresent(remainingStatedtransformer::retiredAttributeParent);
                tasks.add(remainingStatedtransformer);
                writers.add(remainingStatedtransformer);
            }

            LOG.info("Started processing {} batches", tasks.size());

            TinkExecutor.threadPool().invokeAll(tasks);
            LOG.info("Stated definitions kept active, in their primitive form, where the source retired the axioms: {}",
                    writers.stream().mapToLong(OwlToLogicAxiomTransformerAndWriter::keptActive).sum());

            completedUnitOfWork();

            transaction.commit();
            completedUnitOfWork();
            updateMessage("Completed transformation");
        } finally {
            EntityService.get().endLoadPhase();
            LOG.info("Completed processing of {} stated OWL expressions in {}", count.get(), stopwatch.durationString());
        }
        return null;
    }
}
