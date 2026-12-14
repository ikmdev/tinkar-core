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
package dev.ikm.tinkar.importer.rxnorm;

import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.entity.builder.ActiveStamp;
import dev.ikm.tinkar.entity.builder.KnowledgeSet;
import dev.ikm.tinkar.terms.EntityProxy;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;

/**
 * IKM's RxNorm starter data: the RxNorm module and starter data author, the model concepts and
 * identifier sources RxNorm's classes are written in terms of, and the six annotation patterns, as
 * one ledger section under one stamp the importer gives (the starter data layer).
 *
 * <p>Generated on 2026-12-13 by the ledger generator (IKE-Network/ike-issues#869) from IKM's
 * {@code rxnorm-starter-20250707-pb.zip}, which was authored by hand in Komet: each edit was its
 * own commit at its own time, 131 stamps in all, so each edit of a stated definition was a moment
 * of its own for the reasoner. The latest active state of each component is kept, with the
 * identities IKM minted; IKM's inferred axioms are left out, as assembly derives them.
 */
final class RxnormStarterData {

    private RxnormStarterData() {
    }

    /**
     * Declares every component under one stamp.
     *
     * @param set   the knowledge set the components are declared in
     * @param stamp the stamp every component is written under
     */
    static void compose(KnowledgeSet set, ActiveStamp stamp) {
        component0(set, stamp);
        component1(set, stamp);
        component2(set, stamp);
        component3(set, stamp);
        component4(set, stamp);
        component5(set, stamp);
        component6(set, stamp);
        component7(set, stamp);
        component8(set, stamp);
        component9(set, stamp);
        component10(set, stamp);
        component11(set, stamp);
        component12(set, stamp);
        component13(set, stamp);
        component14(set, stamp);
        component15(set, stamp);
        component16(set, stamp);
        component17(set, stamp);
        component18(set, stamp);
        component19(set, stamp);
        component20(set, stamp);
        component21(set, stamp);
        component22(set, stamp);
        component23(set, stamp);
        component24(set, stamp);
        component25(set, stamp);
        component26(set, stamp);
        component27(set, stamp);
        component28(set, stamp);
        component29(set, stamp);
        component30(set, stamp);
    }

    private static void component0(KnowledgeSet set, ActiveStamp stamp) {
        set.pattern("Qualitative Distinction Pattern", PublicIds.of("d2a8460f-0676-4f0b-aa0f-b6275b5506a0")).at(stamp)
                .meaning(EntityProxy.Concept.make("Qualitative Distinction Semantic", PublicIds.of("330c25fb-313a-4e96-8516-7bb8022a332d"))).purpose(EntityProxy.Concept.make("Qualitative Distinction Semantic", PublicIds.of("330c25fb-313a-4e96-8516-7bb8022a332d"))).field(EntityProxy.Concept.make("Text for Qualitative Distinction", PublicIds.of("b33b4b92-124c-4bb8-81a7-4d92c714e784")), EntityProxy.Concept.make("Drug Qualitative Distinction", PublicIds.of("628b1bf3-704c-4f4a-8c28-0d84f18da7cf")), KernelConcept.STRING).field(KernelConcept.LANGUAGE_CONCEPT_NID_FOR_DESCRIPTION, KernelConcept.LANGUAGE, KernelConcept.COMPONENT_FIELD)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("23a28e69-8e02-4b96-bd2f-2bcd94a510e1"), KernelConcept.ENGLISH_LANGUAGE, "Qualitative Distinction Pattern", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                ;
    }

    private static void component1(KnowledgeSet set, ActiveStamp stamp) {
        set.pattern("Schedule Pattern", PublicIds.of("e52dd008-06db-4a8d-940c-6988bf42d26a")).at(stamp)
                .meaning(EntityProxy.Concept.make("Schedule Semantic", PublicIds.of("e5e720b8-2899-44d8-b72f-22b49ab2be19"))).purpose(EntityProxy.Concept.make("Schedule Semantic", PublicIds.of("e5e720b8-2899-44d8-b72f-22b49ab2be19"))).field(EntityProxy.Concept.make("Text for Schedule", PublicIds.of("60c0239e-7f89-496f-beab-e0c2cb5fb6a3")), EntityProxy.Concept.make("Drug Schedule", PublicIds.of("d353bed5-35a8-4349-b4ab-79074bff9d18")), KernelConcept.STRING).field(EntityProxy.Concept.make("Language for Schedule", PublicIds.of("1561f545-d7e0-404a-8063-3ba6dc483410")), KernelConcept.LANGUAGE, KernelConcept.COMPONENT_FIELD)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("8b5efb92-8506-442d-8076-34d34fd1c8e4"), KernelConcept.ENGLISH_LANGUAGE, "Schedule Pattern", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                ;
    }

    private static void component2(KnowledgeSet set, ActiveStamp stamp) {
        set.pattern("Human Drug Pattern", PublicIds.of("3a85992d-820d-4d7a-9ec3-e2af7a7bbfb3")).at(stamp)
                .meaning(EntityProxy.Concept.make("Human Drug Semantic", PublicIds.of("5d149ccf-3d4e-4994-8045-238224b1a472"))).purpose(EntityProxy.Concept.make("Human Drug Semantic", PublicIds.of("5d149ccf-3d4e-4994-8045-238224b1a472"))).field(EntityProxy.Concept.make("Human Drug Identifier", PublicIds.of("a31169af-8b9a-4ef3-9cce-fef79434358e")), EntityProxy.Concept.make("Human Drug Identifier", PublicIds.of("a31169af-8b9a-4ef3-9cce-fef79434358e")), KernelConcept.COMPONENT_FIELD)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("8c4f6e5b-b245-4b74-9a69-abc9eda19981"), KernelConcept.ENGLISH_LANGUAGE, "Human Drug Pattern", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                ;
    }

    private static void component3(KnowledgeSet set, ActiveStamp stamp) {
        set.pattern("Quantity Pattern", PublicIds.of("05a40a30-1456-42a2-aa27-c902fe4185d8")).at(stamp)
                .meaning(EntityProxy.Concept.make("Quantity Semantic", PublicIds.of("d0015b4e-d3bf-4068-9997-9ec22dc35d94"))).purpose(EntityProxy.Concept.make("Quantity Semantic", PublicIds.of("d0015b4e-d3bf-4068-9997-9ec22dc35d94"))).field(EntityProxy.Concept.make("Text for Quantity", PublicIds.of("91089d31-5893-4033-9d07-fb03555c0b96")), EntityProxy.Concept.make("Drug Quantity", PublicIds.of("2ca0b0c4-4d8e-46b5-901d-c125164a6a3f")), KernelConcept.STRING)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("f941a06d-966c-47bb-bd9e-5959be78cc49"), KernelConcept.ENGLISH_LANGUAGE, "Quantity Pattern", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                ;
    }

    private static void component4(KnowledgeSet set, ActiveStamp stamp) {
        set.pattern("Veterinarian Drug Pattern", PublicIds.of("590fc8df-8cd8-4338-80b0-7ca2bceeb677")).at(stamp)
                .meaning(EntityProxy.Concept.make("Veterinarian Drug Semantic", PublicIds.of("89f9ef24-da69-4b62-bc8d-e849dbd23c48"))).purpose(EntityProxy.Concept.make("Veterinarian Drug Semantic", PublicIds.of("89f9ef24-da69-4b62-bc8d-e849dbd23c48"))).field(EntityProxy.Concept.make("Veterinarian Drug Identifier", PublicIds.of("1cc614bd-7d47-4ae0-811d-aa3a2874652d")), EntityProxy.Concept.make("Veterinarian Drug Identifier", PublicIds.of("1cc614bd-7d47-4ae0-811d-aa3a2874652d")), KernelConcept.COMPONENT_FIELD)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("7425bafa-3a9c-4e5c-a38e-692e1ca32d94"), KernelConcept.ENGLISH_LANGUAGE, "Veterinarian Drug Pattern", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                ;
    }

    private static void component5(KnowledgeSet set, ActiveStamp stamp) {
        set.pattern("Tallman Synonym Pattern", PublicIds.of("8b5f06c8-4ec5-4918-8a6c-fa11fe41264a")).at(stamp)
                .meaning(EntityProxy.Concept.make("Description", PublicIds.of("87118daf-d28c-55fb-8657-cd6bc8425600"))).purpose(KernelConcept.DESCRIPTION_ACCEPTABILITY).field(EntityProxy.Concept.make("Tallman Synonym", PublicIds.of("2db79d40-280a-4697-8b7b-284d1f4de275")), KernelConcept.DESCRIPTION_ACCEPTABILITY, KernelConcept.COMPONENT_FIELD)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("b15c0b16-0a1b-4028-86f9-9d2acef6c8f9"), KernelConcept.ENGLISH_LANGUAGE, "Tallman Synonym Pattern", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                ;
    }

    private static void component6(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("RxNorm Module", PublicIds.of("eaeb4482-4c5b-4c0c-9d41-fa021bd10c30")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("5c0a8dcf-3bf9-4b2a-b621-ca62c49b6ee1"), KernelConcept.ENGLISH_LANGUAGE, "RxNorm Module", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("c96dba71-f2bb-485b-a5fe-f5dcd67a40d6"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Module", PublicIds.of("40d1c869-b509-32f8-b735-836eac577a67"))))))
                ;
    }

    private static void component7(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("RxNorm Starter Data Author", PublicIds.of("2449b622-3e00-4cc8-b386-ed87ead8286b")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("3db96ec3-3dac-4f1d-8800-dee4cd4f8b38"), KernelConcept.ENGLISH_LANGUAGE, "RxNorm Starter Data Author", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("d5fcf7fe-6edc-42f7-8e1b-9897d9a5fed7"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.USER))))
                ;
    }

    private static void component8(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("cc66cad2-686d-4c1f-baf4-49a03124a6b2"), KernelConcept.ENGLISH_LANGUAGE, "RxNorm Model Concept", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("559dfffd-139b-4c5f-8be1-61bbf96af1d1"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Model concept", PublicIds.of("7bbd4210-381c-11e7-9598-0800200c9a66"))))))
                ;
    }

    private static void component9(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("RxNorm Name", PublicIds.of("739fb766-d627-43a6-811c-93fac1067423")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("8856ad0e-d0fa-4871-acdd-34c9e00c283d"), KernelConcept.ENGLISH_LANGUAGE, "RxNorm Name", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("250dab2a-9882-4b68-ba9e-9acd83941a8c"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component10(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("RxNorm Synonym", PublicIds.of("8c815276-2978-4d34-b536-a43834c32419")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("b4c8dc34-79e6-45ee-a619-2f76c67e4f68"), KernelConcept.ENGLISH_LANGUAGE, "RxNorm Synonym", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("c29c939a-836b-4b46-ace4-7754743ffa22"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component11(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Prescribable Synonym", PublicIds.of("6f7f132c-607a-40a8-af8e-843e739cf0d5")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("4b2258ea-7a15-4823-ba22-0cf19eee2a35"), KernelConcept.ENGLISH_LANGUAGE, "Prescribable Synonym", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("de562508-9a75-4ad0-9a65-069df1203dd5"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component12(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("SNOMED CT Identifier Source", PublicIds.of("a7035c97-c728-4e9e-99bb-21d3f5384583")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("c51d1d01-3425-4dad-8176-59288825e1ae"), KernelConcept.ENGLISH_LANGUAGE, "SNOMED CT Identifier Source", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("e2ff9444-1be2-42b3-9233-90c1c7b2fb12"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component13(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("RxNorm Concept Unique Identifier", PublicIds.of("edcf08eb-f5c1-4893-9a51-53a9d8201d8f")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("f67a5f86-6982-412e-b96c-2e99be52b7e2"), KernelConcept.ENGLISH_LANGUAGE, "RxNorm Concept Unique Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("566db3fd-2b99-4a61-8753-aed4a06544c7"), KernelConcept.ENGLISH_LANGUAGE, "RxCUI", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("f8e41280-4493-4a82-9155-bf54899d4b7e"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component14(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Veterans Health Administration National Drug File", PublicIds.of("0385c5c5-9749-4625-8c83-b638bfec8fda")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("a2f21e29-615f-46e6-9228-24a5f1c252a5"), KernelConcept.ENGLISH_LANGUAGE, "Veterans Health Administration National Drug File", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("5adfcb46-d4be-45a6-8935-c0ad2c8c5667"), KernelConcept.ENGLISH_LANGUAGE, "VUID", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("6c7754c3-1a8c-4f0f-a2f5-ccaed07a907f"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component15(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("National Drug Code", PublicIds.of("aea76ea1-5ee2-485f-8a4e-5d94610fe84f")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("6ae36b85-56d2-4cd3-969b-0dfed49f2c9c"), KernelConcept.ENGLISH_LANGUAGE, "National Drug Code", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("e75947ec-d345-41b6-8096-153b98f2352c"), KernelConcept.ENGLISH_LANGUAGE, "NDC", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("43733761-a9fb-433b-bb0a-f82a820d17f2"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component16(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Qualitative Distinction Semantic", PublicIds.of("330c25fb-313a-4e96-8516-7bb8022a332d")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("81779217-b45b-4b28-9e9a-283e3d1b31db"), KernelConcept.ENGLISH_LANGUAGE, "Qualitative Distinction Semantic", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("539e0745-ab48-4dfc-8da2-947827c42387"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component17(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Text for Qualitative Distinction", PublicIds.of("b33b4b92-124c-4bb8-81a7-4d92c714e784")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("df0cefa8-95de-4ec0-8c76-d391f79439b7"), KernelConcept.ENGLISH_LANGUAGE, "Text for Qualitative Distinction", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("2b716920-4f08-473a-bef9-261744a65549"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component18(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Drug Qualitative Distinction", PublicIds.of("628b1bf3-704c-4f4a-8c28-0d84f18da7cf")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("7d423431-5c22-4beb-a6a3-125639c997aa"), KernelConcept.ENGLISH_LANGUAGE, "Drug Qualitative Distinction", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("b5d02432-fa5f-46b5-9ab1-2d52ad788e75"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component19(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Quantity Semantic", PublicIds.of("d0015b4e-d3bf-4068-9997-9ec22dc35d94")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("cac57bb2-3497-44c9-a186-e08e218c4f03"), KernelConcept.ENGLISH_LANGUAGE, "Quantity Semantic", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("2eb3d264-c6d6-4297-8205-b0921e52cb2a"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component20(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Text for Quantity", PublicIds.of("91089d31-5893-4033-9d07-fb03555c0b96")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("8cd6a802-758f-4c4d-bdd5-746e42f0460e"), KernelConcept.ENGLISH_LANGUAGE, "Text for Quantity", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("714e8f4f-1c04-4d13-8c77-3daa4587ff13"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component21(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Drug Quantity", PublicIds.of("2ca0b0c4-4d8e-46b5-901d-c125164a6a3f")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("40caa629-920a-4c09-9f16-cf00f8602f8c"), KernelConcept.ENGLISH_LANGUAGE, "Drug Quantity", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("ca3b20e7-fd13-4567-aed9-63fb04ecce2d"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component22(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Schedule Semantic", PublicIds.of("e5e720b8-2899-44d8-b72f-22b49ab2be19")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("416e7fbc-b9d7-4290-851e-8df56010f568"), KernelConcept.ENGLISH_LANGUAGE, "Schedule Semantic", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("b82bbfb0-11f2-44c0-a349-f8c1662bb897"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component23(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Text for Schedule", PublicIds.of("60c0239e-7f89-496f-beab-e0c2cb5fb6a3")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("096ee232-d959-4fe6-968e-c5c412bfa644"), KernelConcept.ENGLISH_LANGUAGE, "Text for Schedule", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("d129810e-34b8-4671-9992-96d4bd261665"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component24(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Drug Schedule", PublicIds.of("d353bed5-35a8-4349-b4ab-79074bff9d18")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("5f71c9c6-b95b-4dee-bf49-b3990065f97f"), KernelConcept.ENGLISH_LANGUAGE, "Drug Schedule", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("b94ebc46-6967-4fa1-acc3-26a79393e92f"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component25(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Language for Schedule", PublicIds.of("1561f545-d7e0-404a-8063-3ba6dc483410")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("81bfef70-2b69-4ef9-856f-24555274002a"), KernelConcept.ENGLISH_LANGUAGE, "Language for Schedule", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("2d1dc65f-060d-4792-9679-5c9f8bd21cab"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component26(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Human Drug Semantic", PublicIds.of("5d149ccf-3d4e-4994-8045-238224b1a472")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("fcf28943-d22e-4690-b634-acbeaef0a4f7"), KernelConcept.ENGLISH_LANGUAGE, "Human Drug Semantic", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("080cb52d-f6ae-44a1-8351-c93114891054"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component27(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Human Drug Identifier", PublicIds.of("a31169af-8b9a-4ef3-9cce-fef79434358e")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("1e4f6dfb-0c33-4c1a-9a81-b9096852ea6b"), KernelConcept.ENGLISH_LANGUAGE, "Human Drug Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("b5b7913a-23e7-4adc-8c33-e7a64fb98b80"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component28(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Veterinarian Drug Semantic", PublicIds.of("89f9ef24-da69-4b62-bc8d-e849dbd23c48")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("a3e7ae18-dfdc-487d-9535-0747d21ae18a"), KernelConcept.ENGLISH_LANGUAGE, "Veterinarian Drug Semantic", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("e67a7e32-7645-4589-a439-2bcde27ec055"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component29(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Veterinarian Drug Identifier", PublicIds.of("1cc614bd-7d47-4ae0-811d-aa3a2874652d")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("af5f5ee1-6758-491d-82ba-a4c9c21cd1ac"), KernelConcept.ENGLISH_LANGUAGE, "Veterinarian Drug Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("93f7c3fe-f862-4703-b5e8-eee147c48746"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }

    private static void component30(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Tallman Synonym", PublicIds.of("2db79d40-280a-4697-8b7b-284d1f4de275")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("4ec4a66b-3555-4edf-aadf-908f7ccd19a1"), KernelConcept.ENGLISH_LANGUAGE, "Tallman Synonym", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("c12eded9-2565-4f17-8a6f-62931ff68b9c"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("RxNorm Model Concept", PublicIds.of("2e68050b-b733-49f0-bf7d-29e312841d48"))))))
                ;
    }
}
