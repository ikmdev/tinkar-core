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
package dev.ikm.tinkar.entity.transform;

import org.eclipse.collections.impl.map.mutable.primitive.IntObjectHashMap;
import org.eclipse.collections.impl.list.mutable.primitive.IntArrayList;
import org.eclipse.collections.api.map.primitive.MutableIntObjectMap;
import org.eclipse.collections.api.map.primitive.ImmutableIntObjectMap;
import org.eclipse.collections.api.list.primitive.MutableIntList;
import org.eclipse.collections.api.list.primitive.ImmutableIntList;
import dev.ikm.tinkar.entity.changeset.SchemaIds;
import dev.ikm.tinkar.common.id.LongIdList;
import dev.ikm.tinkar.common.id.LongIdSet;
import dev.ikm.tinkar.common.id.LongIds;
import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.id.Nid;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.util.time.DateTimeUtil;
import dev.ikm.tinkar.component.location.PlanarPoint;
import dev.ikm.tinkar.component.location.SpatialPoint;
import dev.ikm.tinkar.entity.*;
import dev.ikm.tinkar.entity.graph.DiGraphEntity;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.EntityVertex;
import dev.ikm.tinkar.schema.ConceptChronology;
import dev.ikm.tinkar.schema.ConceptVersion;
import dev.ikm.tinkar.schema.DiGraph;
import dev.ikm.tinkar.schema.DiTree;
import dev.ikm.tinkar.schema.Field;
import dev.ikm.tinkar.schema.FieldArray;
import dev.ikm.tinkar.schema.FieldDefinition;
import dev.ikm.tinkar.schema.IntToIntMap;
import dev.ikm.tinkar.schema.IntToMultipleIntMap;
import dev.ikm.tinkar.schema.PatternChronology;
import dev.ikm.tinkar.schema.PatternVersion;
import dev.ikm.tinkar.schema.SemanticChronology;
import dev.ikm.tinkar.schema.SemanticVersion;
import dev.ikm.tinkar.schema.StampChronology;
import dev.ikm.tinkar.schema.StampVersion;
import dev.ikm.tinkar.schema.TinkarMsg;
import dev.ikm.tinkar.schema.Vertex;
import dev.ikm.tinkar.schema.VertexUUID;
import dev.ikm.tinkar.terms.EntityBinding;
import dev.ikm.tinkar.terms.EntityProxy;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.list.primitive.ImmutableLongList;
import org.eclipse.collections.api.list.primitive.MutableLongList;
import org.eclipse.collections.api.map.primitive.ImmutableIntIntMap;
import org.eclipse.collections.api.map.primitive.ImmutableLongObjectMap;
import org.eclipse.collections.api.map.primitive.MutableIntIntMap;
import org.eclipse.collections.api.map.primitive.MutableLongObjectMap;
import org.eclipse.collections.impl.factory.primitive.LongObjectMaps;
import org.eclipse.collections.impl.list.mutable.primitive.LongArrayList;
import org.eclipse.collections.impl.map.mutable.primitive.IntIntHashMap;
import org.eclipse.collections.impl.map.mutable.primitive.LongObjectHashMap;

import java.util.concurrent.ConcurrentHashMap;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.*;
import java.util.function.Consumer;

import static dev.ikm.tinkar.common.service.PrimitiveData.SCOPED_PATTERN_PUBLICID_FOR_NID;

public class TinkarSchemaToEntityTransformer {
    private static TinkarSchemaToEntityTransformer INSTANCE;
    private TinkarSchemaToEntityTransformer() {
    }
    public static TinkarSchemaToEntityTransformer getInstance() {
        if (INSTANCE == null) {
            synchronized (TinkarSchemaToEntityTransformer.class) {
                if (INSTANCE == null) {
                    INSTANCE = new TinkarSchemaToEntityTransformer();
                }
            }
        }
        return INSTANCE;
    }
    public void transform(TinkarMsg pbTinkarMsg, Consumer<Entity<? extends EntityVersion>> entityConsumer, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer) {
        Entity entity = switch (pbTinkarMsg.getValueCase()) {
            case CONCEPT_CHRONOLOGY -> transformConceptChronology(pbTinkarMsg.getConceptChronology(), stampEntityConsumer);
            case SEMANTIC_CHRONOLOGY -> transformSemanticChronology(pbTinkarMsg.getSemanticChronology(), stampEntityConsumer);
            case PATTERN_CHRONOLOGY -> transformPatternChronology(pbTinkarMsg.getPatternChronology(), stampEntityConsumer);
            case STAMP_CHRONOLOGY -> transformStampChronology(pbTinkarMsg.getStampChronology(), stampEntityConsumer);
            case VALUE_NOT_SET -> throw new IllegalStateException("Tinkar message value not set");
            default -> throw new IllegalStateException("Unexpected value: " + pbTinkarMsg.getValueCase());
        };
        if(entityConsumer != null) {
            entityConsumer.accept(entity);
        }
    }
    protected ConceptEntity<? extends ConceptEntityVersion> transformConceptChronology(ConceptChronology pbConceptChronology) {
        return transformConceptChronology(pbConceptChronology, null);
    }
    protected ConceptEntity<? extends ConceptEntityVersion> transformConceptChronology(ConceptChronology pbConceptChronology, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer) {
        if(pbConceptChronology.getConceptVersionsCount() == 0){
            throw new RuntimeException("Exception thrown, Concept Chronology can't contain zero versions");
        }
        long conceptNid = nidForConcept(pbConceptChronology.getPublicId());
        PublicId conceptPublicId = transformPublicId(pbConceptChronology.getPublicId());
        RecordListBuilder<ConceptVersionRecord> conceptVersions = RecordListBuilder.make();
        if (conceptPublicId.uuidCount() == 0) {
            throw new IllegalStateException("No UUIDs in PublicId.");
        }
        PublicIdentifierRecord conceptIdRecord = PublicIdentifierRecord.make(conceptPublicId);
        ConceptRecord conceptRecord = ConceptRecordBuilder.builder()
                .leastSignificantBits(conceptIdRecord.leastSignificantBits())
                .mostSignificantBits(conceptIdRecord.mostSignificantBits())
                .additionalUuidLongs(conceptIdRecord.additionalUuidLongs())
                .nid(conceptNid)
                .versions(conceptVersions)
                .build();

        for (ConceptVersion pbConceptVersion : pbConceptChronology.getConceptVersionsList()) {
            conceptVersions.add(transformConceptVersion(pbConceptVersion, conceptRecord, stampEntityConsumer));
        }
        return ConceptRecordBuilder.builder(conceptRecord).versions(conceptVersions).build();
    }
    protected ConceptVersionRecord transformConceptVersion(ConceptVersion pbConceptVersion, ConceptRecord concept, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer) {
        return ConceptVersionRecordBuilder.builder()
                .chronology(concept)
                .stampNid(nidForStamp(pbConceptVersion.getStampChronologyPublicId()))
                .build();
    }

    protected SemanticEntity<? extends SemanticEntityVersion> transformSemanticChronology(SemanticChronology pbSemanticChronology){
        return transformSemanticChronology(pbSemanticChronology, null);
    }

    protected SemanticEntity<? extends SemanticEntityVersion> transformSemanticChronology(SemanticChronology pbSemanticChronology, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer){
        if(pbSemanticChronology.getSemanticVersionsCount() == 0){
            throw new RuntimeException("Exception thrown, Semantic Chronology can't contain zero versions");
        }
        RecordListBuilder<SemanticVersionRecord> semanticVersions = RecordListBuilder.make();

        PublicId semanticPublicId = transformPublicId(pbSemanticChronology.getPublicId());
        dev.ikm.tinkar.schema.PublicId pbPattern = pbSemanticChronology.getPatternForSemanticPublicId();

        SemanticRecord semanticRecord;
        // The pattern by sequence (format 3) or by public id; the semantic's own nid is minted
        // under it, so its public id is needed either way.
        final long patternNid = bySequence(pbPattern) ? nidOfSequence(pbPattern) : nidForPattern(transformPublicId(pbPattern));
        final PublicId patternPublicId = bySequence(pbPattern) ? patternPublicIdOf(patternNid) : transformPublicId(pbPattern);

        // For sequential NID providers (single-pass import), we can assign a NID without
        // requiring the entity to exist in the database. Entity.nid() will create/retrieve
        // the NID based on PublicId alone; a format-3 reference resolves by sequence.
        final long referencedComponentNid = nidOf(pbSemanticChronology.getReferencedComponentPublicId());

        if (semanticPublicId.uuidCount() > 0) {
            long semanticNid = nidForSemantic(patternPublicId, semanticPublicId);
            PublicIdentifierRecord semanticIdRecord = PublicIdentifierRecord.make(semanticPublicId);
            semanticRecord = SemanticRecordBuilder.builder()
                    .leastSignificantBits(semanticIdRecord.leastSignificantBits())
                    .mostSignificantBits(semanticIdRecord.mostSignificantBits())
                    .additionalUuidLongs(semanticIdRecord.additionalUuidLongs())
                    .nid(semanticNid)
                    .patternNid(patternNid)
                    .referencedComponentNid(referencedComponentNid)
                    .versions(semanticVersions)
                    .build();
        } else {
            throw new IllegalStateException("No UUIDs in PublicId.");
        }
        for(SemanticVersion pbSemanticVersion : pbSemanticChronology.getSemanticVersionsList()){
            semanticVersions.add(transformSemanticVersion(pbSemanticVersion, semanticRecord, stampEntityConsumer));
        }
        return SemanticRecordBuilder.builder(semanticRecord).versions(semanticVersions).build();
    }
    //This is creating PBSemanticVersion (line 314 Tinkar.proto)
    protected SemanticVersionRecord transformSemanticVersion(SemanticVersion pbSemanticVersion, SemanticRecord semantic, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer){
        MutableList<Object> fieldValues = Lists.mutable.ofInitialCapacity(pbSemanticVersion.getFieldsCount());
        for(Field pbField : pbSemanticVersion.getFieldsList()){
            Object transformedObject = EntityRecordFactory.externalToInternalObject(transformField(pbField, stampEntityConsumer));
            fieldValues.add(transformedObject);
        }
        return SemanticVersionRecordBuilder.builder()
                .chronology(semantic)
                //TODO: Need to add the stamp consumer here
                .stampNid(nidForStamp(pbSemanticVersion.getStampChronologyPublicId()))
                .fieldValues(fieldValues.toImmutable())
                .build();
    }
    protected PatternEntity<? extends PatternEntityVersion> transformPatternChronology(PatternChronology pbPatternChronology) {
        return transformPatternChronology(pbPatternChronology,null);
    }
    //Pattern Transformation
    //This is creating a PatternChronology (line 270 Tinkar.proto)
    protected PatternEntity<? extends PatternEntityVersion> transformPatternChronology(PatternChronology pbPatternChronology, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer){
        if(pbPatternChronology.getPatternVersionsCount() == 0){
            throw new RuntimeException("Exception thrown, Pattern Chronology can't contain zero versions");
        }
        RecordListBuilder<PatternVersionRecord> patternVersions = RecordListBuilder.make();
        PublicId patternPublicId = transformPublicId(pbPatternChronology.getPublicId());
        PatternRecord patternRecord;
        if (patternPublicId.uuidCount() > 0) {
            PublicIdentifierRecord patternIdRecord = PublicIdentifierRecord.make(patternPublicId);
            patternRecord = PatternRecordBuilder.builder()
                    .leastSignificantBits(patternIdRecord.leastSignificantBits())
                    .mostSignificantBits(patternIdRecord.mostSignificantBits())
                    .additionalUuidLongs(patternIdRecord.additionalUuidLongs())
                    .nid(nidForPattern(patternPublicId))
                    .versions(patternVersions)
                    .build();
        } else {
            throw new IllegalStateException("No UUIDs in PublicId.");
        }
        for(PatternVersion pbPatternVersion : pbPatternChronology.getPatternVersionsList()){
            patternVersions.add(transformPatternVersion(pbPatternVersion, patternRecord, stampEntityConsumer));
        }
        return PatternRecordBuilder.builder(patternRecord).versions(patternVersions).build();
    }
    protected PatternVersionRecord transformPatternVersion(PatternVersion pbPatternVersion, PatternRecord pattern, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer){
        MutableList<FieldDefinitionRecord> fieldDefinition = Lists.mutable
                .withInitialCapacity(pbPatternVersion.getFieldDefinitionsCount());
        //TODO: Is this a proper way to grab NID?
        long patternNid = pattern.nid();
        long patternStampNid = nidForStamp(pbPatternVersion.getStampChronologyPublicId());
        long semanticPurposeNid = nidForConcept(pbPatternVersion.getReferencedComponentPurposePublicId());
        long semanticMeaningNid = nidForConcept(pbPatternVersion.getReferencedComponentMeaningPublicId());
        for(FieldDefinition pbFieldDefinition : pbPatternVersion.getFieldDefinitionsList()){
            fieldDefinition.add(transformFieldDefinitionRecord(pbFieldDefinition, patternStampNid, patternNid));
        }
        return PatternVersionRecordBuilder.builder()
                .chronology(pattern)
                .stampNid(patternStampNid)
                .semanticPurposeNid(semanticPurposeNid)
                .semanticMeaningNid(semanticMeaningNid)
                .fieldDefinitions(fieldDefinition.toImmutable())
                .build();
    }
    //STAMP Transformation
    //This is creating PBStampChronology (line 209 Tinkar.proto)
    public StampRecord transformStampChronology(StampChronology stampChronology, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer){
        if(stampChronology.getPublicId() == null){
            throw new RuntimeException("Exception thrown, STAMP Public is null.");
        }
        RecordListBuilder<StampVersionRecord> stampVersions = RecordListBuilder.make();
        if (!stampChronology.hasFirstStampVersion()) {
            throw new IllegalStateException("Missing first Stamp version from the Stamp Chronology");
        }
        PublicId stampPublicId = transformPublicId(stampChronology.getPublicId());
        StampRecord stampRecord;
        if (stampPublicId.uuidCount() > 0) {
            long stampNid = nidForStamp(stampChronology.getPublicId());
            PublicIdentifierRecord stampIdRecord = PublicIdentifierRecord.make(stampPublicId);
            stampRecord = StampRecordBuilder.builder()
                    .leastSignificantBits(stampIdRecord.leastSignificantBits())
                    .mostSignificantBits(stampIdRecord.mostSignificantBits())
                    .additionalUuidLongs(stampIdRecord.additionalUuidLongs())
                    .nid(stampNid)
                    .versions(stampVersions)
                    .build();
        } else {
            throw new IllegalStateException("No UUIDs in PublicId.");
        }
        stampVersions.add(transformStampVersion(stampChronology.getFirstStampVersion(), stampRecord));
        if(stampChronology.hasSecondStampVersion()){
            stampVersions.add(transformStampVersion(stampChronology.getSecondStampVersion(), stampRecord));
        }

        StampEntity<? extends StampEntityVersion> stampEntity = StampRecordBuilder.builder(stampRecord).versions(stampVersions).build();
        if(stampEntityConsumer != null){
            stampEntityConsumer.accept((StampEntity<StampEntityVersion>) stampEntity);
        }
        return (StampRecord) stampEntity;
    }
    protected StampVersionRecord transformStampVersion(StampVersion pbStampVersion, StampRecord stampRecord){
         // Every field checked before any is resolved, so the refusal names the one missing rather
         // than whatever resolving the others ran into.
         requireStampField(pbStampVersion.getStatusPublicId(), "a status");
         requireStampField(pbStampVersion.getAuthorPublicId(), "an author");
         requireStampField(pbStampVersion.getModulePublicId(), "a module");
         requireStampField(pbStampVersion.getPathPublicId(), "a path");
         return StampVersionRecordBuilder.builder()
                .chronology(stampRecord)
                .stateNid(nidForConcept(pbStampVersion.getStatusPublicId()))
                .time(pbStampVersion.getTime())
                .authorNid(nidForConcept(pbStampVersion.getAuthorPublicId()))
                .moduleNid(nidForConcept(pbStampVersion.getModulePublicId()))
                .pathNid(nidForConcept(pbStampVersion.getPathPublicId()))
                .build();
    }
    /** Refuses a STAMP version field with no public id: neither a UUID nor a sequence. */
    private static void requireStampField(dev.ikm.tinkar.schema.PublicId publicId, String field) {
        if (!bySequence(publicId) && !SchemaIds.hasUuids(publicId)) {
            throw new IllegalStateException("A STAMP version needs " + field + " public id");
        }
    }

    //Field Definition Transformation
    //This creates PBFieldDefinition (line 256 in Tinkar.proto)
    protected FieldDefinitionRecord transformFieldDefinitionRecord(FieldDefinition pbFieldDefinition,
                                                                   long patternVersionStampNid, long patternNid) {
        long meaningNid = nidForConcept(pbFieldDefinition.getMeaningPublicId());
        long purposeNid = nidForConcept(pbFieldDefinition.getPurposePublicId());
        long dataTypeNid = nidForConcept(pbFieldDefinition.getDataTypePublicId());
        return FieldDefinitionRecordBuilder.builder()
                .meaningNid(meaningNid)
                .purposeNid(purposeNid)
                .dataTypeNid(dataTypeNid)
                .patternVersionStampNid(patternVersionStampNid)
                .patternNid(patternNid)
                .build();
    }
    protected Object transformField(Field pbField){
        return transformField(pbField, null);
    }
    //Field Transformation
    //TODO: Use generics in transformField class rather than returning an object
    protected Object transformField(Field pbField, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer){
        return switch (pbField.getValueCase()) {
            case BOOLEAN_VALUE -> pbField.getBooleanValue();
            case BYTES_VALUE -> pbField.getBytesValue().toByteArray();
            case FLOAT_VALUE -> pbField.getFloatValue();
            case INT_VALUE -> pbField.getIntValue();
            case TIME_VALUE -> DateTimeUtil.epochMsToInstant(pbField.getTimeValue());
            case STRING_VALUE -> pbField.getStringValue();
            case PLANAR_POINT -> transformPlanarPoint(pbField.getPlanarPoint());
            case SPATIAL_POINT -> transformSpatialPoint(pbField.getSpatialPoint());
            case DI_GRAPH -> transformDigraph(pbField.getDiGraph(), stampEntityConsumer);
            case DI_TREE -> transformDiTreeEntity(pbField.getDiTree(), stampEntityConsumer);
            //TODO: A Graph Entity needs to be created here
            case GRAPH -> throw new UnsupportedOperationException("createGraphEntity not implemented");
            case PUBLIC_ID -> transformPublicId(pbField.getPublicId());
            case PUBLIC_IDS -> transformPublicIdList(pbField.getPublicIds());
            case PUBLIC_IDSET -> transformPublicIdSet(pbField.getPublicIdset());
            case INT_TO_INT_MAP -> parsePredecessors(Collections.singletonList(pbField.getIntToIntMap()));
            case INT_TO_MULTIPLE_INT_MAP -> parseSuccessors(Collections.singletonList(pbField.getIntToMultipleIntMap()));
            case VALUE_NOT_SET -> throw new IllegalStateException("PBField value not set");
            case VERTEX_UUID -> transformVertexUUID(pbField.getVertexUuid());
            case VERTEX  -> transformVertexEntity(pbField.getVertex(), stampEntityConsumer);
            case BIG_DECIMAL -> transformBigDecimal(pbField.getBigDecimal());
            case LONG -> transformLong(pbField.getLong());
            // Object arrays arrive as a FieldArray message, transformed element-wise —
            // the read side of the OBJECT_ARRAY round trip (IKE-Network/ike-issues#885).
            case OBJECT_ARRAY -> transformFieldArray(pbField.getObjectArray(), stampEntityConsumer);
        };
    }

    /**
     * Transforms a protobuf {@link FieldArray} to the object-array field value it
     * carries: each element is transformed as an ordinary field, in order — symmetric
     * with {@code EntityToTinkarSchemaTransformer.toPBFieldArray}
     * (IKE-Network/ike-issues#885).
     *
     * @param pbFieldArray        the protobuf array to transform
     * @param stampEntityConsumer receives any stamp entities nested elements carry
     * @return the object array
     */
    protected Object[] transformFieldArray(FieldArray pbFieldArray,
                                           Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer) {
        Object[] elements = new Object[pbFieldArray.getValuesCount()];
        for (int index = 0; index < elements.length; index++) {
            elements[index] = transformField(pbFieldArray.getValues(index), stampEntityConsumer);
        }
        return elements;
    }
    /**
     * Format 3: the nid of each component of the changeset being imported, by its sequence in
     * the component table ({@code nids[sequence]}, from 1). Bound by the importer around the
     * records pass, so a reference by sequence resolves with an array read.
     */
    public static final ScopedValue<long[]> SCOPED_SEQUENCE_NIDS = ScopedValue.newInstance();

    /** Format 3: the public id of each pattern by nid, from the table, so a semantic's pattern needs no record yet. */
    public static final ScopedValue<Map<Long, PublicId>> SCOPED_PATTERN_IDS = ScopedValue.newInstance();

    /** Pattern public ids by nid, for a semantic whose pattern is given by sequence. */
    private final ConcurrentHashMap<Long, PublicId> patternPublicIds = new ConcurrentHashMap<>();

    /** Whether a schema public id is a format-3 reference by sequence rather than by UUID. */
    protected static boolean bySequence(dev.ikm.tinkar.schema.PublicId pbPublicId) {
        return pbPublicId.hasSequence() && pbPublicId.getUuidBitsCount() == 0 && pbPublicId.getUuidsCount() == 0;
    }

    /** The nid a sequence resolves to through the table registered for this import. */
    protected static long nidOfSequence(dev.ikm.tinkar.schema.PublicId pbPublicId) {
        if (!SCOPED_SEQUENCE_NIDS.isBound()) {
            throw new IllegalStateException("A record refers to component sequence " + pbPublicId.getSequence()
                    + " but no component table is registered for this import");
        }
        long[] nids = SCOPED_SEQUENCE_NIDS.get();
        int sequence = pbPublicId.getSequence();
        if (sequence <= 0 || sequence >= nids.length) {
            throw new IllegalStateException("Component sequence " + sequence
                    + " is outside the component table of " + (nids.length - 1) + " component(s)");
        }
        return nids[sequence];
    }

    /** The nid of a referenced component: by sequence, else by its public id as the store knows it. */
    protected long nidOf(dev.ikm.tinkar.schema.PublicId pbPublicId) {
        return bySequence(pbPublicId) ? nidOfSequence(pbPublicId) : Entity.nid(transformPublicId(pbPublicId));
    }

    /** The public id of a pattern by nid, read once; a format-3 semantic names its pattern by sequence. */
    protected PublicId patternPublicIdOf(long patternNid) {
        if (SCOPED_PATTERN_IDS.isBound()) {
            PublicId fromTable = SCOPED_PATTERN_IDS.get().get(patternNid);
            if (fromTable != null) {
                return fromTable;
            }
        }
        return patternPublicIds.computeIfAbsent(patternNid, nid -> EntityHandle.get(nid).expectEntity().publicId());
    }

    /**
     * A schema public id as a public id. A format-3 reference by sequence becomes a proxy by
     * nid, which the entity codec stores as that nid; a record's own public id always carries
     * its UUIDs, so this is never asked to name a record by sequence alone.
     */
    protected PublicId transformPublicId(dev.ikm.tinkar.schema.PublicId pbPublicId){
        if (bySequence(pbPublicId)) {
            return EntityProxy.make(nidOfSequence(pbPublicId));
        }
        if (!SchemaIds.hasUuids(pbPublicId)){
            throw new RuntimeException("Exception thrown, null Public ID is present.");
        }
        return SchemaIds.toPublicId(pbPublicId);
    }
    protected LongIdList transformPublicIdList(dev.ikm.tinkar.schema.PublicIdList pbPublicIdList) {
        if(pbPublicIdList.getPublicIdsCount() == 0){
            return LongIds.list.empty();
        }
        long[] nids = new long[pbPublicIdList.getPublicIdsCount()];
        for(int i = 0; i < pbPublicIdList.getPublicIdsCount(); i++) {
            nids[i] = nidOf(pbPublicIdList.getPublicIds(i));
        }
        return LongIds.list.of(nids);
    }
    protected LongIdSet transformPublicIdSet(dev.ikm.tinkar.schema.PublicIdSet pbPublicIdSet) {
        if(pbPublicIdSet.getPublicIdsCount() == 0){
            return LongIds.set.empty();
        }
        long[] nids = new long[pbPublicIdSet.getPublicIdsCount()];
        for(int i = 0; i < pbPublicIdSet.getPublicIdsCount(); i++) {
            nids[i] = nidOf(pbPublicIdSet.getPublicIds(i));

        }
        return LongIds.set.of(nids);
    }
    protected UUID transformVertexUUID(VertexUUID vertexUUID) {
        return SchemaIds.toUuid(vertexUUID);
    }
    protected DiGraphEntity<EntityVertex> transformDigraph(DiGraph pbDiGraph, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer){
        List<IntToMultipleIntMap> PredecessorMapList = pbDiGraph.getPredecessorMapList();
        List<IntToMultipleIntMap> SuccessorMapList = pbDiGraph.getSuccessorMapList();
        // The protobuf form carries root vertex INDEXES; the entity form carries the
        // root VERTICES themselves. The previous code cast the index list
        // (ImmutableLongList) straight to ImmutableList<EntityVertex>, which throws
        // ClassCastException for any graph with at least one root — resolve each index
        // against the parsed vertex map instead (IKE-Network/ike-issues#885).
        ImmutableList<EntityVertex> vertexMap = parseVertices(pbDiGraph.getVerticesList(),
                pbDiGraph.getVerticesCount(), stampEntityConsumer);
        MutableList<EntityVertex> roots = Lists.mutable.ofInitialCapacity(pbDiGraph.getRootsCount());
        parseRootSequences(pbDiGraph).forEach(rootIndex -> roots.add(vertexMap.get(rootIndex)));
        return new DiGraphEntity<>(
                roots.toImmutable(),
                vertexMap,
                parsePredecessorAndSuccessorMaps(SuccessorMapList,
                        pbDiGraph.getSuccessorMapCount()),
                parsePredecessorAndSuccessorMaps(PredecessorMapList,
                        pbDiGraph.getPredecessorMapCount()));
    }
    //TODO: Created and need to get more context to finish. This the same as Successor parse atm.
    protected ImmutableIntObjectMap<ImmutableIntList> parsePredecessorAndSuccessorMaps(List<IntToMultipleIntMap> predecessorSuccessorMapList, int predecessorSuccessorMapCount) {
        MutableIntObjectMap<ImmutableIntList> mutableIntObjectMap = new IntObjectHashMap<>();
        predecessorSuccessorMapList.forEach(pbIntToMultipleIntMap -> {
            MutableIntList mutableIntList = new IntArrayList();
            pbIntToMultipleIntMap.getTargetsList().forEach(mutableIntList::add);
            mutableIntObjectMap.put(pbIntToMultipleIntMap.getSource(), mutableIntList.toImmutable());
        });
        return mutableIntObjectMap.toImmutable();
    }
    protected DiTreeEntity transformDiTreeEntity(DiTree pbDiTree, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer) {
        return new DiTreeEntity(
                EntityVertex.make(transformVertexEntity(pbDiTree.getVertices(pbDiTree.getRoot()), stampEntityConsumer)),
                parseVertices(pbDiTree.getVerticesList(), pbDiTree.getVerticesCount(), stampEntityConsumer),
                parseSuccessors(pbDiTree.getSuccessorMapList()),
                parsePredecessors(pbDiTree.getPredecessorMapList()));
    }
    protected ImmutableIntList parseRootSequences(DiGraph pbDiGraph) {
        MutableIntList rootSequences = new IntArrayList(pbDiGraph.getRootsCount());
        pbDiGraph.getRootsList().forEach(rootSequences::add);
        return rootSequences.toImmutable();
    }
    protected ImmutableIntObjectMap<ImmutableIntList> parseSuccessors(List<IntToMultipleIntMap> successorMapList) {
        MutableIntObjectMap<ImmutableIntList> mutableIntObjectMap = new IntObjectHashMap<>();
        successorMapList.forEach(pbIntToMultipleIntMap -> {
            MutableIntList mutableIntList = new IntArrayList();
            pbIntToMultipleIntMap.getTargetsList().forEach(mutableIntList::add);
            mutableIntObjectMap.put(pbIntToMultipleIntMap.getSource(), mutableIntList.toImmutable());
        });
        return mutableIntObjectMap.toImmutable();
    }
    protected static ImmutableIntIntMap parsePredecessors(List<IntToIntMap> predecesorMapList) {
        MutableIntIntMap mutableIntIntMap = new IntIntHashMap();
        predecesorMapList.forEach(pbIntToIntMap -> mutableIntIntMap.put(pbIntToIntMap.getSource(), pbIntToIntMap.getTarget()));
        return mutableIntIntMap.toImmutable();
    }
    protected ImmutableList<EntityVertex> parseVertices(List<Vertex> pbVertices, int pbVertexCount, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer) {
        MutableList<EntityVertex> vertexMap = Lists.mutable.ofInitialCapacity(pbVertexCount);
        pbVertices.forEach(pbVertex -> vertexMap.add(EntityVertex.make(transformVertexEntity(pbVertex, stampEntityConsumer))));
        return vertexMap.toImmutable();
    }
    protected EntityVertex transformVertexEntity(Vertex pbVertex, Consumer<StampEntity<StampEntityVersion>> stampEntityConsumer){
        UUID vertexID = transformVertexUUID(pbVertex.getVertexUuid());
        MutableLongObjectMap<Object> properties =  LongObjectMaps.mutable.empty();
        EntityVertex storedVertex = EntityVertex.make(vertexID, nidOf(pbVertex.getMeaningPublicId()));
        storedVertex.setVertexIndex(pbVertex.getIndex());
        pbVertex.getPropertiesList().forEach(property -> {
            Object propertyObject = transformField(property.getField(), stampEntityConsumer);
            long keyNid = bySequence(property.getPublicId()) ? nidOfSequence(property.getPublicId()) : createConceptRecord(property).nid();
            if (propertyObject instanceof EntityProxy proxy) {
                properties.put(keyNid, referenceOfKind(proxy.nid()));
            } else if (propertyObject instanceof PublicId publicId) {
                // a component the store has is referred to by the kind its nid has; one it lacks, as a concept
                properties.put(keyNid, PrimitiveData.get().hasPublicId(publicId)
                        ? referenceOfKind(Entity.nid(publicId)) : EntityProxy.Concept.make(publicId));
            } else {
                properties.put(keyNid, propertyObject);
            }
        });
        storedVertex.setProperties(properties);
        return storedVertex;
    }

    /**
     * A reference that a vertex property makes, of the kind its nid has. A property refers to a
     * concept most often; it may also refer to a semantic, as a statement that names another
     * statement does, or to a pattern. The schema writes every reference as a public id, so the
     * kind is read from the nid. The format-3 codec refuses a reference whose kind is not its
     * nid's (IKE-Network/ike-issues#1313), so a reference to a semantic read as one to a concept
     * made its record, and with it the whole change set, fail to load.
     *
     * @param nid the nid of the component referred to
     * @return a reference to a concept, a pattern, a STAMP or a semantic, as the nid says; a
     *         reference to a concept for a nid that does not say
     */
    static EntityProxy referenceOfKind(long nid) {
        if (!Nid.isValid64(nid)) {
            return EntityProxy.Concept.make(nid);
        }
        return switch (Nid.patternSequence64(nid)) {
            case Nid.CONCEPT_SEQUENCE_64 -> EntityProxy.Concept.make(nid);
            case Nid.PATTERN_OF_PATTERNS_SEQUENCE_64 -> EntityProxy.Pattern.make(nid);
            case Nid.STAMP_SEQUENCE_64 -> EntityProxy.Stamp.make(nid);
            default -> EntityProxy.Semantic.make(nid);
        };
    }


    // TODO revist below logic to create conceptRecord. Version info is missing below. Need to figure out to populate it.

    private ConceptRecord createConceptRecord(Vertex.Property property) {
        if(property.getPublicId() == null){
            throw new RuntimeException("Exception thrown, STAMP Public id is null.");
        }
        PublicId conceptPublicId = transformPublicId(property.getPublicId());
        RecordListBuilder<ConceptVersionRecord> conceptVersionRecords = RecordListBuilder.make();
        ConceptRecord conceptRecord;

        if (conceptPublicId.uuidCount() > 0) {
            long conceptNid = nidForConcept(conceptPublicId);
            PublicIdentifierRecord conceptIdRecord = PublicIdentifierRecord.make(conceptPublicId);
            conceptRecord = ConceptRecordBuilder.builder()
                    .leastSignificantBits(conceptIdRecord.leastSignificantBits())
                    .mostSignificantBits(conceptIdRecord.mostSignificantBits())
                    .additionalUuidLongs(conceptIdRecord.additionalUuidLongs())
                    .nid(conceptNid)
                    .versions(conceptVersionRecords)
                    .build();
        } else {
            throw new IllegalStateException("No UUIDs in PublicId.");
        }


      //  ConceptEntity<? extends ConceptEntityVersion> conceptEntity = ConceptRecordBuilder.builder().versions().build();

        return conceptRecord;
    }

    protected PlanarPoint transformPlanarPoint(dev.ikm.tinkar.schema.PlanarPoint planarPoint){
        return new PlanarPoint(
                planarPoint.getX(),
                planarPoint.getY()
        );
    }
    protected SpatialPoint transformSpatialPoint(dev.ikm.tinkar.schema.SpatialPoint spatialPoint){
        return new SpatialPoint(
                spatialPoint.getX(),
                spatialPoint.getY(),
                spatialPoint.getZ()
        );
    }

    protected BigDecimal transformBigDecimal(dev.ikm.tinkar.schema.BigDecimal bigDecimal) {
        return new BigDecimal(new BigInteger(bigDecimal.getValue()),
                bigDecimal.getScale(),
                new MathContext(bigDecimal.getPrecision()));
    }

    protected Long transformLong(dev.ikm.tinkar.schema.Long value) {
        return value.getValue();
    }

    /**
     * Generates a nid for a component within a pattern context (protobuf version).
     *
     * @param patternNid the pattern nid providing context
     * @param pbPublicId protobuf PublicId of the component
     * @return the generated nid
     */
    protected long nidFor(long patternNid, dev.ikm.tinkar.schema.PublicId pbPublicId) {
        if (bySequence(pbPublicId)) {
            return nidOfSequence(pbPublicId);
        }
        PublicId patternPublicId = EntityHandle.get(patternNid).expectEntity().publicId();
        PublicId componentPublicId = transformPublicId(pbPublicId);
        return ScopedValue
                .where(SCOPED_PATTERN_PUBLICID_FOR_NID, patternPublicId)
                .call(() -> PrimitiveData.nid(componentPublicId));
    }

    /**
     * Generates a nid for a component within a pattern context (protobuf version).
     *
     * @param patternPublicId the pattern PublicId providing context
     * @param pbPublicId protobuf PublicId of the component
     * @return the generated nid
     */
    protected long nidForSemantic(PublicId patternPublicId, dev.ikm.tinkar.schema.PublicId pbPublicId) {
        if (bySequence(pbPublicId)) {
            return nidOfSequence(pbPublicId);
        }
        PublicId componentPublicId = transformPublicId(pbPublicId);
        return ScopedValue
                .where(SCOPED_PATTERN_PUBLICID_FOR_NID, patternPublicId)
                .call(() -> Entity.nid(componentPublicId));
    }

    protected long nidForSemantic(PublicId patternPublicId, PublicId semanticPublicId) {
        return ScopedValue
                .where(SCOPED_PATTERN_PUBLICID_FOR_NID, patternPublicId)
                .call(() -> Entity.nid(semanticPublicId));
    }

    protected long nidForPattern(dev.ikm.tinkar.schema.PublicId pbPublicId) {
        if (bySequence(pbPublicId)) {
            return nidOfSequence(pbPublicId);
        }
        PublicId componentPublicId = transformPublicId(pbPublicId);
        return ScopedValue
                .where(SCOPED_PATTERN_PUBLICID_FOR_NID, EntityBinding.Pattern.pattern())
                .call(() -> Entity.nid(componentPublicId));
    }

    protected long nidForPattern(PublicId patternPublicId) {
        return ScopedValue
                .where(SCOPED_PATTERN_PUBLICID_FOR_NID, EntityBinding.Pattern.pattern())
                .call(() -> Entity.nid(patternPublicId));
    }

    protected long nidForStamp(dev.ikm.tinkar.schema.PublicId pbPublicId) {
        if (bySequence(pbPublicId)) {
            return nidOfSequence(pbPublicId);
        }
        PublicId componentPublicId = transformPublicId(pbPublicId);
        return ScopedValue
                .where(SCOPED_PATTERN_PUBLICID_FOR_NID, EntityBinding.Stamp.pattern())
                .call(() -> Entity.nid(componentPublicId));
    }

    protected long nidForStamp(PublicId stampPublicId) {
        return ScopedValue
                .where(SCOPED_PATTERN_PUBLICID_FOR_NID, EntityBinding.Stamp.pattern())
                .call(() -> Entity.nid(stampPublicId));
    }

    protected long nidForConcept(dev.ikm.tinkar.schema.PublicId pbPublicId) {
        if (bySequence(pbPublicId)) {
            return nidOfSequence(pbPublicId);
        }
        PublicId componentPublicId = transformPublicId(pbPublicId);
        return ScopedValue
                .where(SCOPED_PATTERN_PUBLICID_FOR_NID, EntityBinding.Concept.pattern())
                .call(() -> Entity.nid(componentPublicId));
    }

    protected long nidForConcept(PublicId conceptPublicId) {
        return ScopedValue
                .where(SCOPED_PATTERN_PUBLICID_FOR_NID, EntityBinding.Concept.pattern())
                .call(() -> Entity.nid(conceptPublicId));
    }
}
