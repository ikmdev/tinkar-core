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

import dev.ikm.tinkar.common.id.Nid;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;
import dev.ikm.tinkar.common.id.LongIds;
import dev.ikm.tinkar.common.service.DiagnosticText;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.service.TrackingCallable;
import dev.ikm.tinkar.common.util.uuid.UuidT5Generator;
import dev.ikm.tinkar.coordinate.logic.PremiseType;
import dev.ikm.tinkar.coordinate.stamp.StampCoordinateRecord;
import dev.ikm.tinkar.coordinate.stamp.StampPositionRecord;
import dev.ikm.tinkar.coordinate.stamp.StateSet;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.stamp.calculator.StampCalculator;
import dev.ikm.tinkar.coordinate.stamp.calculator.StampCalculatorWithCache;
import dev.ikm.tinkar.entity.*;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalAxiom;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.LogicalExpression;
import dev.ikm.tinkar.entity.transaction.Transaction;
import dev.ikm.tinkar.terms.EntityBinding;
import dev.ikm.tinkar.terms.State;
import org.eclipse.collections.api.factory.Lists;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static dev.ikm.tinkar.common.service.PrimitiveData.SCOPED_PATTERN_PUBLICID_FOR_NID;

/**
 * Writes the stated definition of each concept from its OWL axioms, one version for each time the
 * axioms changed.
 * <p>
 * A concept has one stated definition, and each version supersedes the one before. A source that
 * retires a concept retires its axioms with it. The stated definition is not retired with them:
 * at that time it gets one more active version, the primitive form of the axioms the source
 * retired. The retired concept keeps its place under its parents, and nothing is inferred to be
 * under it or equivalent to it. A retired attribute is written the same way, as a primitive concept
 * under the parent attributes its property axioms state, and is no longer a role.
 */
public class OwlToLogicAxiomTransformerAndWriter extends TrackingCallable<Void> {

    private static final Logger LOG = LoggerFactory.getLogger(OwlToLogicAxiomTransformerAndWriter.class);

    private final long destinationPatternNid;
    private final List<TransformationGroup> transformationRecords;
    private Transaction transaction;
    private long authorNid = KernelConcept.USER.nid();
    private long moduleNid = Integer.MAX_VALUE;
    private long pathNid = Integer.MAX_VALUE;
    /** Which OWL versions, by their STAMP, this transform writes EL++ versions for. */
    private java.util.function.Predicate<StampEntity<?>> sources = stamp -> true;
    /** The parent of a retired attribute whose axioms state no parent; empty to write it as stated. */
    private java.util.OptionalLong retiredAttributeParent = java.util.OptionalLong.empty();
    /** How many times a source retired a concept's axioms and the stated definition was kept active. */
    private final java.util.concurrent.atomic.LongAdder keptActive = new java.util.concurrent.atomic.LongAdder();

    /**
	 * @param transaction           - if supplied, this does NOT commit the
	 *                              transaction. If not supplied, this creates (and
	 *                              commits) its own transaction.
     * @param transformationRecords
     */
    public OwlToLogicAxiomTransformerAndWriter(Transaction transaction, List<TransformationGroup> transformationRecords,
                                               long destinationPatternNid) {

        this.transaction = transaction;
        this.transformationRecords = transformationRecords;
        this.destinationPatternNid = destinationPatternNid;
        updateTitle("EL++ OWL transformation");
        updateMessage("");
        addToTotalWork(transformationRecords.size());
    }

    public OwlToLogicAxiomTransformerAndWriter(Transaction transaction, List<TransformationGroup> transformationRecords,
                                               long destinationPatternNid, long authorNid, long moduleNid, long pathNid) {
        this(transaction, transformationRecords, destinationPatternNid);
        this.authorNid = authorNid;
        this.moduleNid = moduleNid;
        this.pathNid = pathNid;
    }

    /**
     * Writes EL++ versions only for the OWL versions whose STAMP a predicate accepts: those a
     * layered import wrote. A concept the import merged with a concept of a layer beneath carries
     * that layer's OWL history too, which the layer's own import already transformed; written
     * again under this transform's module, each would be a second version at the layer's own time
     * on the same path, which a path cannot hold.
     *
     * @param sources which OWL versions, by their STAMP, to write EL++ versions for
     */
    public OwlToLogicAxiomTransformerAndWriter(Transaction transaction, List<TransformationGroup> transformationRecords,
                                               long destinationPatternNid, long authorNid, long moduleNid, long pathNid,
                                               java.util.function.Predicate<StampEntity<?>> sources) {
        this(transaction, transformationRecords, destinationPatternNid, authorNid, moduleNid, pathNid);
        this.sources = sources;
    }

    /**
     * Names the parent of a retired attribute whose axioms state no parent, such as one the source
     * stated only as transitive. With it such an attribute is a primitive concept under that
     * parent, as a retired attribute whose axioms state a parent attribute is under that one.
     * Without it such an attribute is written as stated.
     *
     * @param parentNid the parent concept, the source's own root of its object attributes
     * @return this writer
     */
    public OwlToLogicAxiomTransformerAndWriter retiredAttributeParent(long parentNid) {
        this.retiredAttributeParent = java.util.OptionalLong.of(parentNid);
        return this;
    }

    /**
     * @return how many times, in this batch, a source retired a concept's axioms and the stated
     * definition was kept active, in its primitive form
     */
    public long keptActive() {
        return keptActive.sum();
    }

    @Override
    public Void compute() throws Exception {
        boolean commitTransaction = this.transaction == null;
        if (commitTransaction) {
            this.transaction = Transaction.make("OwlTransformerAndWriter");
        }
        int count = 0;

        LOG.debug("starting batch transform of {} records", transformationRecords.size());
        for (TransformationGroup transformationGroup : transformationRecords) {
            try {
                transformOwlExpressions(transformationGroup.conceptNid, transformationGroup.semanticNids, transformationGroup.getPremiseType());
            } catch (Exception e) {
                LOG.error("Error in Owl Transform: ", e);
            }
            if (count % 1000 == 0) {
                updateMessage("Processing concept: " + PrimitiveData.text(transformationGroup.conceptNid));
                LOG.trace("Processing concept: {}", PrimitiveData.text(transformationGroup.conceptNid));
            }
            count++;
            completedUnitOfWork();
        }
        if (commitTransaction) {
            transaction.commit();
        }
        LOG.debug("Finished processing batch of: {}", count);
        return null;
    }

    /**
     * Transform relationships.
     *
     * @param premiseType the stated
     */
    private void transformOwlExpressions(long conceptNid, long[] owlNids, PremiseType premiseType) throws Exception {
        updateMessage("Converting " + premiseType + " Owl expressions");

        List<SemanticEntity> owlEntitiesForConcept = new ArrayList<>();
        Set<StampCoordinateRecord> stampCoordinates = new HashSet<>();

        for (long owlNid : owlNids) {
            EntityHandle.get(owlNid).entity().filter(e -> !e.canceled()).ifPresent(owlSemantic -> {
                owlEntitiesForConcept.add((SemanticEntity) owlSemantic);
            });
        }

        for (SemanticEntity<? extends SemanticEntityVersion> owlChronology : owlEntitiesForConcept) {
            for (long stampNid : owlChronology.stampNids().toArray()) {
                StampEntity<? extends StampEntityVersion> stamp = EntityService.get().getStampFast(stampNid);
                if (!sources.test(stamp)) {
                    continue;
                }
                StampPositionRecord stampPos = StampPositionRecord.make(stamp.time(), stamp.pathNid());
                long[] moduleWithOrigins = StampCalculatorWithCache.getModuleWithOrigins(stampPos, stamp.moduleNid());
                StampCoordinateRecord stampCoordinate = StampCoordinateRecord.make(StateSet.ACTIVE, stampPos)
                        .withModuleNids(LongIds.set.of(moduleWithOrigins))
                        .withModulePriorityNidList(LongIds.list.of(moduleWithOrigins));
                long writeModuleNid = (!Nid.isNotApplicable(moduleNid) ? moduleNid : stamp.moduleNid());
                long writePathNid = (!Nid.isNotApplicable(pathNid) ? pathNid : stamp.pathNid());
                StampVersionRecordBuilder writeStampBuilder = StampVersionRecordBuilder.builder()
                        .stateNid(State.ACTIVE.nid())
                        .time(stamp.time())
                        .authorNid(authorNid)
                        .moduleNid(writeModuleNid)
                        .pathNid(writePathNid);

                if (stampCoordinates.contains(stampCoordinate)) {
                    // Continue if the logical definition at this stamp has already been written
                    // Possible when a module has more than one owl axiom and both have been updated in the same release
                    continue;
                }
                stampCoordinates.add(stampCoordinate);

                LogicalExpression logicalExpression = generateLogicalExpression(conceptNid, owlEntitiesForConcept, stampCoordinate);
                if (logicalExpression == null && stamp.state() == State.INACTIVE) {
                    // No axiom is active at this time: the source retired them, as it does when it retires
                    // the concept. The stated definition is not retired with them. It gets an active
                    // version, the primitive form of the axioms retired at this time.
                    logicalExpression = primitiveOfAxiomsRetiredAt(conceptNid, owlEntitiesForConcept, stampPos, moduleWithOrigins);
                    if (logicalExpression != null) {
                        keptActive.increment();
                    }
                } else if (logicalExpression == null) {
                    // Any other state, such as withdrawn: write a version with the STAMP's own state.
                    stampCoordinate = StampCoordinateRecord.make(StateSet.of(stamp.state()), stampPos)
                            .withModuleNids(LongIds.set.of(moduleWithOrigins))
                            .withModulePriorityNidList(LongIds.list.of(moduleWithOrigins));
                    writeStampBuilder.stateNid(stamp.stateNid());
                    logicalExpression = generateLogicalExpression(conceptNid, owlEntitiesForConcept, stampCoordinate);
                }

                if (logicalExpression != null) {
                    if (logicalExpression.nodesOfType(LogicalAxiom.LogicalSet.NecessarySet.class).size() > 1) {
                        // Need to merge necessary sets.
                        LOG.warn("\n\n{} has expression with multiple necessary sets: {}\n\n",
                                PrimitiveData.text(conceptNid), logicalExpression);
                    }

                    // See if a semantic already exists in this pattern referencing this concept...
                    List<SemanticEntity<SemanticEntityVersion>> destinationSemantics =
                            EntityService.get().semanticsForComponentOfPattern(conceptNid, destinationPatternNid).toList();
                    switch (destinationSemantics.size()) {
                        case 0 -> newSemanticWithVersion(conceptNid, logicalExpression, writeStampBuilder.build());
                        case 1 -> addSemanticVersionIfAbsent(conceptNid, logicalExpression, writeStampBuilder.build(), stampCoordinate, destinationSemantics.getFirst().nid());
                        default -> throw new IllegalStateException("To many graphs for component: " + DiagnosticText.component(conceptNid));
                    }
                }
            }
        }
    }

    private LogicalExpression generateLogicalExpression(long ConceptNid, List<SemanticEntity> owlEntities, StampCoordinateRecord stampCoordinate) {
        List<String> owlExpressionsToProcess = new ArrayList<>();
        StampCalculator stampCalc = stampCoordinate.stampCalculator();
        int owlSyntaxIdx = stampCalc.getIndexForMeaning(KernelPattern.OWL_AXIOM_SYNTAX_PATTERN.nid(), KernelConcept.AXIOM_SYNTAX.nid()).orElse(0);
        for (SemanticEntity<SemanticEntityVersion> owlEntity : owlEntities) {
            stampCalc.latest(owlEntity).ifPresent(latestVersion -> {
                owlExpressionsToProcess.add((String) latestVersion.fieldValues().get(owlSyntaxIdx));
            });
        }
        return logicalExpression(ConceptNid, owlExpressionsToProcess, false);
    }

    /**
     * The primitive form of the axioms a source retired at one time: one necessary set of what they
     * stated, for a concept its parents and roles, for an attribute its parent attributes. Only the
     * axioms retired at that time are read. An axiom the source retired earlier,
     * because another replaced it, is not part of the definition the concept last had.
     *
     * @return the expression, or null when no axiom was retired at that time
     */
    private LogicalExpression primitiveOfAxiomsRetiredAt(long conceptNid, List<SemanticEntity> owlEntities,
                                                         StampPositionRecord position, long[] moduleWithOrigins) {
        StampCalculator stampCalc = StampCoordinateRecord.make(StateSet.ACTIVE_AND_INACTIVE, position)
                .withModuleNids(LongIds.set.of(moduleWithOrigins))
                .withModulePriorityNidList(LongIds.list.of(moduleWithOrigins))
                .stampCalculator();
        int owlSyntaxIdx = stampCalc.getIndexForMeaning(KernelPattern.OWL_AXIOM_SYNTAX_PATTERN.nid(), KernelConcept.AXIOM_SYNTAX.nid()).orElse(0);
        List<String> retiredAxioms = new ArrayList<>();
        for (SemanticEntity<SemanticEntityVersion> owlEntity : owlEntities) {
            stampCalc.latest(owlEntity).ifPresent(latestVersion -> {
                if (!latestVersion.active() && latestVersion.time() == position.time()) {
                    retiredAxioms.add((String) latestVersion.fieldValues().get(owlSyntaxIdx));
                }
            });
        }
        return logicalExpression(conceptNid, retiredAxioms, true);
    }

    private LogicalExpression logicalExpression(long conceptNid, List<String> owlExpressions, boolean primitive) {
        if (owlExpressions.isEmpty()) {
            return null;
        }

        LogicalExpression logicalExpression = null;
        OwlElExpressionToLogicalExpression transformer = new OwlElExpressionToLogicalExpression(
                owlExpressions, conceptNid, primitive, retiredAttributeParent);
        try {
            logicalExpression = transformer.build();
        } catch (Exception ex) {
            LOG.error("Error: ", ex);
        }
        return logicalExpression;
    }

    private void newSemanticWithVersion(long conceptNid, LogicalExpression logicalExpression, StampVersionRecord writeStamp) {
        // Create UUID from seed and assign SemanticBuilder the value
        Entity<EntityVersion> patternEntity = EntityHandle.get(destinationPatternNid).expectPattern();
        UUID generartedSemanticUuid = UuidT5Generator.singleSemanticUuid(patternEntity,
                EntityHandle.get(conceptNid).expectEntity());
        long semanticNid = ScopedValue
                .where(SCOPED_PATTERN_PUBLICID_FOR_NID, patternEntity.publicId())
                .call(() -> PrimitiveData.nid(generartedSemanticUuid));

        SemanticRecordBuilder newSemanticBuilder = SemanticRecordBuilder.builder()
                .nid(semanticNid)
                .mostSignificantBits(generartedSemanticUuid.getMostSignificantBits())
                .leastSignificantBits(generartedSemanticUuid.getLeastSignificantBits())
                .patternNid(destinationPatternNid)
                .referencedComponentNid(conceptNid)
                .versions(Lists.immutable.empty());

        addNewVersion(logicalExpression, newSemanticBuilder.build(), writeStamp);
    }

    private void addSemanticVersionIfAbsent(long conceptNid, LogicalExpression logicalExpression, StampVersionRecord writeStamp,
                                            StampCoordinateRecord stampCoordinate, long semanticNid) {
        SemanticRecord existingSemantic = EntityHandle.get(semanticNid).expectSemanticRecord();
        Latest<SemanticEntityVersion> latestSemanticVersion = stampCoordinate.stampCalculator().latest(semanticNid);
        if (latestSemanticVersion.isPresent()) {
            StampEntityVersion existingStampVer = latestSemanticVersion.get().stamp().lastVersion();
            // Equal checks ordered for performance - time and module most likely to be unequal
            if (existingStampVer.time() == writeStamp.time() &&
                existingStampVer.moduleNid() == writeStamp.moduleNid() &&
                existingStampVer.stateNid() == writeStamp.stateNid() &&
                existingStampVer.authorNid() == writeStamp.authorNid() &&
                existingStampVer.pathNid() == writeStamp.pathNid()) {
                    DiTreeEntity latestExpression = (DiTreeEntity) latestSemanticVersion.get().fieldValues().get(0);
					/*
					 * if (LOG.isWarnEnabled()) { LOG.
					 * warn("Skipping write of new version: Logical Definition Semantic Version with this STAMP already exists for Concept: {}\nExisting STAMP: {}\nExisting: {}\nNew STAMP: {}\nNew: {}"
					 * , EntityService.get().getEntityFast(conceptNid).publicId().idString(),
					 * existingStampVer.describe(), stampCoordinate, latestExpression,
					 * logicalExpression); }
					 */
            } else {
                addNewVersion(logicalExpression, SemanticRecordBuilder.builder(existingSemantic).build(), writeStamp);
            }
        } else {
            // Add a new version if no version exists at or before the current STAMP - this case already guarantees there is no conflicting stamp / version
            // Possible when a Semantic Version with a later timestamp has already been written
            addNewVersion(logicalExpression, SemanticRecordBuilder.builder(existingSemantic).build(), writeStamp);
        }
    }

    private void addNewVersion(LogicalExpression logicalExpression, SemanticRecord semanticRecord, StampVersionRecord writeStamp) {
        State status = State.fromConceptNid(writeStamp.stateNid());
        StampEntity transactionStamp = transaction.getStamp(status, writeStamp.time(), writeStamp.authorNid(), writeStamp.moduleNid(), writeStamp.pathNid());

        SemanticVersionRecordBuilder semanticVersionBuilder = SemanticVersionRecordBuilder.builder()
                .fieldValues(Lists.immutable.of(logicalExpression.sourceGraph()))
                .stampNid(transactionStamp.nid())
                .chronology(semanticRecord);

        SemanticRecord newSemanticRecord = semanticRecord.analogueBuilder().with(semanticVersionBuilder.build()).build();
        EntityService.get().putEntity(newSemanticRecord);
    }
}
