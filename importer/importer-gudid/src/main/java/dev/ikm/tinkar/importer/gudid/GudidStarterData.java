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
package dev.ikm.tinkar.importer.gudid;

import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.entity.builder.ActiveStamp;
import dev.ikm.tinkar.entity.builder.KnowledgeSet;
import dev.ikm.tinkar.terms.EntityProxy;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.KernelPattern;

/**
 * IKM's GUDID starter data: the GUDID module, author and starter data author, the identifier
 * sources and issuing agencies, the device attribute and medical specialty concepts product codes
 * are stated under, and the device-to-GMDN-term pattern, as one ledger section under one stamp the
 * importer gives (the starter data layer).
 *
 * <p>Generated on 2026-12-13 by the ledger generator (IKE-Network/ike-issues#869) from IKM's
 * {@code gudid-starter-1-52-pb.zip} and {@code gudid-starter-incremental-20250723-pb.zip}, which
 * were authored by hand in Komet: each edit was its own commit at its own time, 353 stamps in all,
 * so each edit of a stated definition was a moment of its own for the reasoner. The latest active
 * state of each component is kept, with the identities IKM minted; IKM's inferred axioms are left
 * out, as assembly derives them.
 *
 * <p>One component is not IKM's: the GUDID starter data author, this layer's stamp author, added by
 * hand on 2026-12-14 so the layer is told apart from the release, as the RxNorm and LOINC starter
 * data are.
 */
final class GudidStarterData {

    private GudidStarterData() {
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
        component31(set, stamp);
        component32(set, stamp);
        starterDataAuthor(set, stamp);
        component33(set, stamp);
        component34(set, stamp);
        component35(set, stamp);
        component36(set, stamp);
        component37(set, stamp);
        component38(set, stamp);
        component39(set, stamp);
        component40(set, stamp);
        component41(set, stamp);
        component42(set, stamp);
        component43(set, stamp);
        component44(set, stamp);
        component45(set, stamp);
        component46(set, stamp);
        component47(set, stamp);
        component48(set, stamp);
        component49(set, stamp);
        component50(set, stamp);
        component51(set, stamp);
        component52(set, stamp);
        component53(set, stamp);
        component54(set, stamp);
        component55(set, stamp);
        component56(set, stamp);
        component57(set, stamp);
        component58(set, stamp);
        component59(set, stamp);
        component60(set, stamp);
        component61(set, stamp);
        component62(set, stamp);
        component63(set, stamp);
        component64(set, stamp);
        component65(set, stamp);
        component66(set, stamp);
        component67(set, stamp);
        component68(set, stamp);
        component69(set, stamp);
        component70(set, stamp);
        component71(set, stamp);
        component72(set, stamp);
        component73(set, stamp);
        component74(set, stamp);
        component75(set, stamp);
        component76(set, stamp);
        component77(set, stamp);
        component78(set, stamp);
        component79(set, stamp);
        component80(set, stamp);
        component81(set, stamp);
        component82(set, stamp);
        component83(set, stamp);
        component84(set, stamp);
    }

    private static void component0(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Premarket Exempt", PublicIds.of("78cbd04a-09a4-4aaf-b830-3f1967a079de")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("f3a881a8-0c18-417e-b261-e38b5b992367"), KernelConcept.ENGLISH_LANGUAGE, "Premarket Exempt", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("3119d5c5-00a3-460e-a019-323aafdc8237"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component1(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Production Identifiers in Unique Device Identifier", PublicIds.of("66665ae6-516f-49ab-9fe2-22a5a6d76af0")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("76660a86-8c9d-4a7e-a45f-8c23d21ce7b9"), KernelConcept.ENGLISH_LANGUAGE, "Production Identifiers in Unique Device Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("c9d59e00-b0f2-430c-8ce9-5bac1c1d484d"), KernelConcept.ENGLISH_LANGUAGE, "Production Identifiers in UDI", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("85d4d034-9c0b-4daf-ba45-01f23d5afb7a"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component2(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Donation Identification Number", PublicIds.of("c85b467b-81c7-40da-ab32-3ef2478de0d0")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("8cb5d950-e3b7-4876-b771-826b6eb314f4"), KernelConcept.ENGLISH_LANGUAGE, "Donation Identification Number", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("5b236201-09b2-44fc-b4b3-0d28df8c6761"), KernelConcept.ENGLISH_LANGUAGE, "Donation ID Number", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("be331b21-8df5-4211-95fd-a7e9710adaad"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Production Identifiers in UDI", PublicIds.of("66665ae6-516f-49ab-9fe2-22a5a6d76af0"))))))
                ;
    }

    private static void component3(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Expiration Date", PublicIds.of("9fc96e05-513a-411a-b7a5-76be648fdf4e")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("cf091dd7-a6e8-4972-9211-b411507bed9d"), KernelConcept.ENGLISH_LANGUAGE, "Expiration Date", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("d9743d7d-b9cb-4ce9-867a-ee5af7c940fa"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Production Identifiers in UDI", PublicIds.of("66665ae6-516f-49ab-9fe2-22a5a6d76af0"))))))
                ;
    }

    private static void component4(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Lot Batch", PublicIds.of("d9dd88b0-951c-4570-ab15-6dc3c4ab0478")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("9f576386-2d0b-410f-86f5-d5070d1ca40d"), KernelConcept.ENGLISH_LANGUAGE, "Lot Batch", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("23fca1fc-f1ae-4d7b-89da-f84cd67eb8eb"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Production Identifiers in UDI", PublicIds.of("66665ae6-516f-49ab-9fe2-22a5a6d76af0"))))))
                ;
    }

    private static void component5(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Manufacturing Date", PublicIds.of("fe4c805b-c642-424d-8194-5727c7cfa2d5")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("3d9bcffc-8490-4196-90c0-c66fb9028fde"), KernelConcept.ENGLISH_LANGUAGE, "Manufacturing Date", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("4c1e1c8e-77b5-4305-80b3-ac5b78322603"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Production Identifiers in UDI", PublicIds.of("66665ae6-516f-49ab-9fe2-22a5a6d76af0"))))))
                ;
    }

    private static void component6(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Serial Number", PublicIds.of("cc2dcf03-c97c-4cdc-b8f4-729f63159a21")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("8a0b2c2a-81d2-4a55-a460-9139a5be2836"), KernelConcept.ENGLISH_LANGUAGE, "Serial Number", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("a20eb3b1-23ba-413e-8e74-275a94d1f772"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Production Identifiers in UDI", PublicIds.of("66665ae6-516f-49ab-9fe2-22a5a6d76af0"))))))
                ;
    }

    private static void component7(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Prescription", PublicIds.of("4ba0b6d9-39d2-4782-a796-58c56aa42c6c")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("f3b146b5-3aad-44ca-ad13-1fdce9082b53"), KernelConcept.ENGLISH_LANGUAGE, "Prescription", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("923ac4c1-2dfc-4e4b-8265-c3ef0ead5bbe"), KernelConcept.ENGLISH_LANGUAGE, "Rx", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("8fe1aee8-c927-47eb-99ef-6115c3efe406"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component8(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Single Use", PublicIds.of("6cfeccfd-401b-4569-b781-5b1b0e9bc2ac")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("01315b7a-d413-42b1-82ae-12c6442c0944"), KernelConcept.ENGLISH_LANGUAGE, "Single Use", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("b27f943a-b261-4f9a-b5c2-58f996759ce7"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component9(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Sterilization Prior To Use", PublicIds.of("69eda8fa-4ebb-44bb-a0b3-b28d9b0a3ba8")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("fc269eae-5889-486d-a647-b6081a5cf341"), KernelConcept.ENGLISH_LANGUAGE, "Sterilization Prior To Use", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("b158f599-3f8d-4552-9905-1bbdeddb0e9d"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component10(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("6201099d-8f8f-4fb0-8de5-b23f8f672c6b"), KernelConcept.ENGLISH_LANGUAGE, "Medical Devices", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("a953d620-2aef-4bff-8ab4-7533bea21191"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.PHENOMENON))))
                ;
    }

    private static void component11(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Anesthesiology", PublicIds.of("eec10bd1-fcd8-4d8c-936c-645f920bcfba")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("25bc3db4-c0fc-4da0-8f58-691ba0f99087"), KernelConcept.ENGLISH_LANGUAGE, "Anesthesiology", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("6c406381-754b-45a8-b059-649c31831679"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component12(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Cardiovascular", PublicIds.of("97cce489-04fb-47ae-abf4-d0cf4185ff36")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("30d525e5-1c3d-4ccb-aa7a-709a60d501a7"), KernelConcept.ENGLISH_LANGUAGE, "Cardiovascular", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("2f3ce86c-e19a-4e79-93f6-9790741ba07e"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component13(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Clinical Chemistry", PublicIds.of("0cc27ea9-b441-4e4c-8baf-888d936f304c")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("c688fe13-9be3-4c17-b137-60fb32e3bfd7"), KernelConcept.ENGLISH_LANGUAGE, "Clinical Chemistry", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("0f344d79-21b9-431b-876f-81b5a546dc99"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component14(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Dental", PublicIds.of("49509c1f-fccf-426b-bddb-302f30ff87ab")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("f28eb1b4-ac1d-4e86-97f5-9761a692029c"), KernelConcept.ENGLISH_LANGUAGE, "Dental", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("6b34e9c3-3fe8-42bf-affb-d98e5054db25"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component15(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Ear, Nose, & Throat", PublicIds.of("9ccd764f-d64d-408c-8000-ef2d503154bb")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("e6f83c26-5d4d-402c-ba57-2d226d6b8d88"), KernelConcept.ENGLISH_LANGUAGE, "Ear, Nose, & Throat", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("a1bcb4d8-178d-4766-af76-d0add418a190"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component16(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Gastroenterology & Urology", PublicIds.of("eb743737-eb31-4d23-af77-c5fec133273d")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("4eb5c6e6-84df-407d-8996-51e3cdb4c418"), KernelConcept.ENGLISH_LANGUAGE, "Gastroenterology & Urology", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("77971fd3-fe32-451f-9f28-e87c8aa750c4"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component17(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("General Hospital", PublicIds.of("822682f2-37e5-4a23-a480-490b71f38104")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("e2b106bf-5d46-4318-a52e-7044e4cd92ea"), KernelConcept.ENGLISH_LANGUAGE, "General Hospital", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("4daba8be-c14b-463c-b3ac-50db4ade55cd"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component18(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Hematology", PublicIds.of("4f4c13df-dc61-420f-bb13-9f59ab26d6a7")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("45e6a195-24d2-45d4-ad03-04a3b9ffeaf9"), KernelConcept.ENGLISH_LANGUAGE, "Hematology", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("7bac38b1-4f82-4dd1-acf5-5fff9967ab88"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component19(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Immunology", PublicIds.of("86027a36-ac17-462b-b864-d0e3f5bd9a74")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("f25236eb-5b8b-4a7e-8f2c-cc414cd6a402"), KernelConcept.ENGLISH_LANGUAGE, "Immunology", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("ab56ae1e-c7e0-4a3d-8ac7-3d75b27398ca"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component20(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Microbiology", PublicIds.of("04b2404e-5535-4c11-8e5a-5a7201336199")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("ebaaa859-3e8b-4bf5-8676-1171e96278ef"), KernelConcept.ENGLISH_LANGUAGE, "Microbiology", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("e6d32a9c-5d0d-408b-b214-459cf30f2575"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component21(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Neurology", PublicIds.of("1f45fa9f-ebcd-41d0-b387-da989066cdbe")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("2ea38719-ecd9-449c-a538-930f712f7ca5"), KernelConcept.ENGLISH_LANGUAGE, "Neurology", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("847f6f2e-1b28-4cc0-bfa1-f7d961096f62"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component22(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Obstetrics/Gynecology", PublicIds.of("2f7f306c-0e5a-484c-8e97-59f923bc7f56")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("3f7c8c1f-b94e-4e9a-92ad-6d6865d50189"), KernelConcept.ENGLISH_LANGUAGE, "Obstetrics/Gynecology", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("5b329624-c55c-4b27-8955-2e53dfb834d7"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component23(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Ophthalmic", PublicIds.of("4f38386d-b5d9-46a2-8e82-27f429e925e0")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("ba3c1a56-630c-43a1-8eba-4537575bfd5b"), KernelConcept.ENGLISH_LANGUAGE, "Ophthalmic", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("12952663-1b05-4425-bd43-72e1e84272f5"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component24(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Orthopedic", PublicIds.of("114c587a-6bda-4036-99bb-ce76a21fce85")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("b23b8229-50be-4509-a592-50b176545c3a"), KernelConcept.ENGLISH_LANGUAGE, "Orthopedic", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("48a92a44-21d0-444b-bce5-a774275814b4"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component25(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Pathology", PublicIds.of("e443fd71-842b-458b-adc4-2c9015e212d5")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("1f956196-3faa-4153-8b2c-1056daa30bec"), KernelConcept.ENGLISH_LANGUAGE, "Pathology", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("d9f77f3e-a8ba-46a0-9b69-218dc26b28b0"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component26(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Physical Medicine", PublicIds.of("08fec815-1598-42c2-99cf-90dd69f0dfdc")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("27933a17-355e-4ba9-a0bc-557c99cfd1de"), KernelConcept.ENGLISH_LANGUAGE, "Physical Medicine", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("d24e3d57-b22f-4ffe-ab6a-92791941fb41"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component27(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Radiology", PublicIds.of("ccc82d08-561a-4e11-9084-083300760957")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("7085eace-03a1-4828-9535-405c7565e2c1"), KernelConcept.ENGLISH_LANGUAGE, "Radiology", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("7231903f-42f9-4fa7-8910-e9a83b84ffb8"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component28(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("General & Plastic Surgery", PublicIds.of("4f79eeba-874a-4b6c-93d4-82f6f49b5815")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("4d625bb1-ba7f-4b15-bb58-0ef57afcfef4"), KernelConcept.ENGLISH_LANGUAGE, "General & Plastic Surgery", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("89d2bd5f-b500-4ecb-8dd1-be127f2cc334"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component29(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Clinical Toxicology", PublicIds.of("e6026812-6a34-4d28-abad-3db727ea9cfc")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("0b827bf1-d9cd-4798-8aa6-eecf40d21e7a"), KernelConcept.ENGLISH_LANGUAGE, "Clinical Toxicology", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("a1358e4c-c590-476d-a3f0-9b3c584a3c9a"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component30(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Unknown Medical Specialty", PublicIds.of("a2daa52b-7f15-404e-adfe-f30959817d04")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("88c4a84b-6582-4fcd-aaf9-c1db9568e00c"), KernelConcept.ENGLISH_LANGUAGE, "Unknown Medical Specialty", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("64eb0b72-55e0-4347-8c23-0ee3d6a42751"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Medical Devices", PublicIds.of("dfc30a34-a99c-4386-9ced-600a96e67c6d"))))))
                ;
    }

    private static void component31(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Global Unique Device Identification Database Module", PublicIds.of("7d48d128-83bc-4831-a00a-56dbf1d2a812")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("afeffd9b-1fc0-4f42-b105-56b15a8c9313"), KernelConcept.ENGLISH_LANGUAGE, "Global Unique Device Identification Database Module", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("dda306df-668c-438a-9377-bfaabd4f2a50"), KernelConcept.ENGLISH_LANGUAGE, "GUDID Module", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("35b236b4-ef04-47a5-b5e7-7f967f6442c2"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Module", PublicIds.of("40d1c869-b509-32f8-b735-836eac577a67"))))))
                ;
    }

    private static void component32(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Global Unique Device Identification Database Author", PublicIds.of("abcc8d16-6c3a-4d74-a83e-e766dcd6fe3d")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("19ad6eb6-db03-4186-99d9-91614f4a69e0"), KernelConcept.ENGLISH_LANGUAGE, "Global Unique Device Identification Database Author", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("0b8f6359-239d-4614-94aa-ae2b81761340"), KernelConcept.ENGLISH_LANGUAGE, "GUDID Author", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("c7fc381f-0ff5-4a97-a342-5cffac081ab6"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.USER))))
                ;
    }

    /**
     * The GUDID starter data author: this layer's stamp author, as the RxNorm and LOINC starter data have
     * theirs. Not in IKM's files, which credited every edit to the GUDID author; added on 2026-12-14.
     */
    private static void starterDataAuthor(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Global Unique Device Identification Database Starter Data Author", PublicIds.of("1ac26818-1e1a-40de-aa20-3abac579c7fb")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("c081332f-8bae-4829-9ad5-2263537bfca7"), KernelConcept.ENGLISH_LANGUAGE, "Global Unique Device Identification Database Starter Data Author", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("7ed66d32-32fa-4a83-b060-e4feebb0e240"), KernelConcept.ENGLISH_LANGUAGE, "GUDID Starter Data Author", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("53707270-1f4a-4c8f-bd8a-162f0469bb3f"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.USER))))
                ;
    }

    private static void component33(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Dun and Bradstreet Number", PublicIds.of("2c3fb6aa-ed70-495c-8440-c06677d73629")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("6f3be7cd-3ec8-4c8a-aa53-4be7540f1fb1"), KernelConcept.ENGLISH_LANGUAGE, "Dun and Bradstreet Number", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("501d0521-6489-47b2-b73f-bcc9d24b7709"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.IDENTIFIER_SOURCE))))
                ;
    }

    private static void component34(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("FDA Product Code", PublicIds.of("f9e9fadd-1870-4eaf-85f2-a694740ec47a")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("5d5c0b19-7fc5-4730-8831-1475c6d46e4a"), KernelConcept.ENGLISH_LANGUAGE, "FDA Product Code", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("889f2e36-7207-4ea0-90cb-1b5fa4bc158d"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.IDENTIFIER_SOURCE))))
                ;
    }

    private static void component35(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Global Standards One", PublicIds.of("bd5c11e4-b0eb-4971-b5bf-7d1ccc778a73")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("5a4af6a9-e64b-4f9a-8dc4-78326cf57465"), KernelConcept.ENGLISH_LANGUAGE, "Global Standards One", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("87753f16-99a9-4a19-99ff-a25f854fd2a2"), KernelConcept.ENGLISH_LANGUAGE, "GS1", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("75b868f8-9de3-4e3d-9ea5-f990ce7a2ef4"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.IDENTIFIER_SOURCE))))
                ;
    }

    private static void component36(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Health Industry Business Communications Council", PublicIds.of("5bc619bd-1080-413c-86b7-0c696605532c")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("04aa91e9-43b6-45bc-a10c-f9aecf160af3"), KernelConcept.ENGLISH_LANGUAGE, "Health Industry Business Communications Council", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("c90d0b17-cc6d-4ef1-bc31-0e303a3d0351"), KernelConcept.ENGLISH_LANGUAGE, "HIBCC", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("30d92baa-d848-4e90-be3f-cd09516e4415"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.IDENTIFIER_SOURCE))))
                ;
    }

    private static void component37(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("International Council for Commonality in Blood Banking Automation", PublicIds.of("8cf247be-cc9e-4a0e-9ab9-77330209a398")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("b3e39abc-9972-46f5-8320-261cf010d5dc"), KernelConcept.ENGLISH_LANGUAGE, "International Council for Commonality in Blood Banking Automation", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("a134d4fe-1882-49e5-b23b-55fbdeb57b4d"), KernelConcept.ENGLISH_LANGUAGE, "ICCBBA", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("3d1d3af0-84be-4cc6-897c-16f190a383d1"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.IDENTIFIER_SOURCE))))
                ;
    }

    private static void component38(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("National Drug Code/National Health Related Items Code", PublicIds.of("f363ef10-4c50-410f-9aa0-95ceef14c658")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("53c3f6b6-b069-4a38-a5c6-54682fa01c36"), KernelConcept.ENGLISH_LANGUAGE, "National Drug Code/National Health Related Items Code", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("00b97499-b429-483e-94ef-6b6f0a69d744"), KernelConcept.ENGLISH_LANGUAGE, "NDC/NHRIC", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("40182b27-2eb9-463c-9f52-ef5389fb6641"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.IDENTIFIER_SOURCE))))
                ;
    }

    private static void component39(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Public Device Record Key", PublicIds.of("4595a20d-22fa-45c6-9197-966ccd4b6a2b")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("bbba2d1c-1ea7-4ffa-8a8d-44a6f664db9a"), KernelConcept.ENGLISH_LANGUAGE, "Public Device Record Key", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("4a4fe7bd-4311-4b2b-a754-434febb4a165"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.IDENTIFIER_SOURCE))))
                ;
    }

    private static void component40(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("FDA Premarket Submission Number", PublicIds.of("8c0fd617-7cd8-4498-8aca-428c5361890b")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("c33c59cc-9d9d-4574-aa29-cdc759785df3"), KernelConcept.ENGLISH_LANGUAGE, "FDA Premarket Submission Number", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("bbdbf7ed-2565-40e0-a78f-0ea0fd04370c"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.IDENTIFIER_SOURCE))))
                ;
    }

    private static void component41(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Global Unique Device Identification Database Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("2cb482aa-b2e8-4611-a193-09ff0e3f68bf"), KernelConcept.ENGLISH_LANGUAGE, "Global Unique Device Identification Database Model Concepts", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("26f5bbf0-5582-44c3-ae46-aa43b1b1930d"), KernelConcept.ENGLISH_LANGUAGE, "GUDID Model Concepts", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("4a007323-0c8a-4c4d-ab72-3338133b726f"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Model concept", PublicIds.of("7bbd4210-381c-11e7-9598-0800200c9a66"))))))
                ;
    }

    private static void component42(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Brand Name", PublicIds.of("0dfba6a6-50bc-4b9c-818b-68ce6854b433")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("11ab0164-2bc3-4c44-bbfa-658160c75dfb"), KernelConcept.ENGLISH_LANGUAGE, "Brand Name", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("b056e27b-2859-479d-a1dd-3a7ba2416c64"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component43(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Device Combination Product", PublicIds.of("bf3e9a89-8f75-414b-b111-c749ff7d8994")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("83903244-8e26-4a82-a451-07fb337fb0d6"), KernelConcept.ENGLISH_LANGUAGE, "Device Combination Product", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("acf801d5-050a-4242-9ce7-d9f39c38b388"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component44(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Device HCTP", PublicIds.of("968b5c1e-652d-4dc8-88c1-0f882184f8ec")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("79199703-814d-49e7-b26a-ac703fe6b48f"), KernelConcept.ENGLISH_LANGUAGE, "Device HCTP", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("9766d07d-f7a9-4359-961d-6e2a27da5428"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component45(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Device ID Type", PublicIds.of("68ea75dc-b5fa-4bd7-98fd-86b43c20ee8b")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("973f5650-53ea-4976-8f41-c2737e27a373"), KernelConcept.ENGLISH_LANGUAGE, "Device ID Type", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("c20638c7-616b-4b7e-9208-a3126bfbc827"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component46(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Direct Marketing Device Identifier", PublicIds.of("7742aebf-e5ee-47be-8e71-131668bec2c1")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("befa53a3-6a20-4154-ac57-9456e0c6179f"), KernelConcept.ENGLISH_LANGUAGE, "Direct Marketing Device Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("728d572f-1bdb-4dae-9d76-1fee105ba03b"), KernelConcept.ENGLISH_LANGUAGE, "Direct Marketing DI", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("128bc980-ca1f-440b-ad64-60680ced337a"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device ID Type", PublicIds.of("68ea75dc-b5fa-4bd7-98fd-86b43c20ee8b"))))))
                ;
    }

    private static void component47(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Package Device Identifier", PublicIds.of("323c2061-0f4c-4f04-81b4-dd03ef55f1e2")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("11bee0f9-bf51-4d20-a84c-3a059383504c"), KernelConcept.ENGLISH_LANGUAGE, "Package Device Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("9377cff9-b29c-447a-bc67-51c3677e2ef9"), KernelConcept.ENGLISH_LANGUAGE, "Package DI", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("8cdbcac2-fd05-4c48-a4fa-1220dc0c64fe"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device ID Type", PublicIds.of("68ea75dc-b5fa-4bd7-98fd-86b43c20ee8b"))))))
                ;
    }

    private static void component48(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Previous Device Identifier", PublicIds.of("9087a24c-4ecd-49d6-9ebb-a7e9eb87c9df")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("7680e604-6d30-4c5c-a22d-7234ed77239a"), KernelConcept.ENGLISH_LANGUAGE, "Previous Device Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("6a1a9752-83f5-4f3d-9e81-f8067ba9bbf1"), KernelConcept.ENGLISH_LANGUAGE, "Previous DI", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("9cd8c8d5-ca9b-4a3a-8297-fa19bc861fec"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device ID Type", PublicIds.of("68ea75dc-b5fa-4bd7-98fd-86b43c20ee8b"))))))
                ;
    }

    private static void component49(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Primary Device Identifier", PublicIds.of("125c52b0-b882-4bb6-875b-e56c8005b455")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("f14872b7-8b40-43d7-9e2f-3437dc204acd"), KernelConcept.ENGLISH_LANGUAGE, "Primary Device Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("cf505c97-d7d1-4550-85c9-219071a8ab1d"), KernelConcept.ENGLISH_LANGUAGE, "Primary DI", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("67322f4b-a99c-447a-8726-bce008ec0b6f"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device ID Type", PublicIds.of("68ea75dc-b5fa-4bd7-98fd-86b43c20ee8b"))))))
                ;
    }

    private static void component50(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Secondary Device Identifier", PublicIds.of("4c139414-fe34-40d0-a8a8-d3f96d79b79f")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("ba8c347c-7766-4183-9e12-e0498aa81184"), KernelConcept.ENGLISH_LANGUAGE, "Secondary Device Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("0cfd122b-e983-47bb-b477-5c60742f3ceb"), KernelConcept.ENGLISH_LANGUAGE, "Secondary DI", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("4199494e-df2d-4920-a234-04c376e5b878"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device ID Type", PublicIds.of("68ea75dc-b5fa-4bd7-98fd-86b43c20ee8b"))))))
                ;
    }

    private static void component51(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Unit of Use Device Identifier", PublicIds.of("5e718a54-574b-43c0-a190-21b0349b5e15")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("c3a98956-fc5d-45c9-82a9-ae0b2bf8dbee"), KernelConcept.ENGLISH_LANGUAGE, "Unit of Use Device Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("93e9eddd-d7f9-4d6b-a445-2cd1fc7d9773"), KernelConcept.ENGLISH_LANGUAGE, "Unit of Use DI", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("db5f12bc-4b1a-482c-9ddb-fef42a3ace1d"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device ID Type", PublicIds.of("68ea75dc-b5fa-4bd7-98fd-86b43c20ee8b"))))))
                ;
    }

    private static void component52(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Device Identifier", PublicIds.of("1d382f32-e0b1-4789-8f44-b80041e4fc3f")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("8e41dfcd-951b-4c6c-b94c-5bd0a837ed4d"), KernelConcept.ENGLISH_LANGUAGE, "Device Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("cc2bc58a-90e2-4069-9234-8f2982ea4d85"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component53(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Device Information", PublicIds.of("42a19730-5c17-4aee-af74-939cb77b0cbf")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("35a7438a-cbf1-4f5a-a569-534adc054113"), KernelConcept.ENGLISH_LANGUAGE, "Device Information", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("4ab85c0a-b756-437f-8d7c-fd9c34846952"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component54(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Catalog Number", PublicIds.of("6a9c54ad-8ce6-4e3e-bcee-5732859fae8b")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("8342f2f3-335e-457b-8b14-96510ce698eb"), KernelConcept.ENGLISH_LANGUAGE, "Catalog Number", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("ff84d3be-28ef-47b3-99ae-5c0e723d602b"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device Information", PublicIds.of("42a19730-5c17-4aee-af74-939cb77b0cbf"))))))
                ;
    }

    private static void component55(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Commercial Distribution Status", PublicIds.of("49a30bf3-a0db-4a75-8218-0c68b3a3709e")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("c4f11021-7373-47d8-bc61-3596746f256e"), KernelConcept.ENGLISH_LANGUAGE, "Commercial Distribution Status", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("21a85cb5-9dc6-4147-8bcb-1b87e6a2c625"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device Information", PublicIds.of("42a19730-5c17-4aee-af74-939cb77b0cbf"))))))
                ;
    }

    private static void component56(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Device Commercial Distribution End Date", PublicIds.of("9678787e-b6ed-4ad1-8f1d-7bedbc90d545")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("88e07a0f-2201-4409-9d61-4f9af51d5be9"), KernelConcept.ENGLISH_LANGUAGE, "Device Commercial Distribution End Date", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("ff7e2cc4-ff5a-462e-8226-b03066892f25"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device Information", PublicIds.of("42a19730-5c17-4aee-af74-939cb77b0cbf"))))))
                ;
    }

    private static void component57(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Device Count", PublicIds.of("a26cdba1-86a2-4d25-baa5-b051e962caf5")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("150c47a9-6c31-40cd-bee0-15b3ca981d1b"), KernelConcept.ENGLISH_LANGUAGE, "Device Count", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("531ef4bd-7572-45e3-84e3-605455fe98c6"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device Information", PublicIds.of("42a19730-5c17-4aee-af74-939cb77b0cbf"))))))
                ;
    }

    private static void component58(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Version Model Number", PublicIds.of("196a08b6-e119-43e0-a5d4-514932744af5")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("9b9eb2e0-5c78-4af7-8329-48a04bc77020"), KernelConcept.ENGLISH_LANGUAGE, "Version Model Number", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("da3c4c08-66d8-4e4a-b6d1-2a616932053b"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device Information", PublicIds.of("42a19730-5c17-4aee-af74-939cb77b0cbf"))))))
                ;
    }

    private static void component59(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Device Kit", PublicIds.of("22b9c5d9-e19b-420d-89e4-8feb45b26365")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("4429cd1b-0f7e-4feb-bc6b-98cf175783e4"), KernelConcept.ENGLISH_LANGUAGE, "Device Kit", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("0852fcb4-33d7-4cb9-abc7-d4bd71572500"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component60(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Device Package Identifier", PublicIds.of("eaabd52e-e9da-479c-9969-d5a1b341ac11")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("71f67635-091a-46d1-9264-5ebd1e9bafbd"), KernelConcept.ENGLISH_LANGUAGE, "Device Package Identifier", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("388a593f-b811-419e-b95f-2c70106ce60e"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component61(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Contains Device Identifier Number", PublicIds.of("22d22b15-067b-4604-b980-4374e6a94d9f")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("11e6a998-a922-40e3-a414-d28d1f47e766"), KernelConcept.ENGLISH_LANGUAGE, "Contains Device Identifier Number", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("c1b7477e-4ce7-4bbd-a1af-b0a6fec225ae"), KernelConcept.ENGLISH_LANGUAGE, "Contains DI Number", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("3712eb68-45d3-4190-a263-56f73cb50d1c"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device Package Identifier", PublicIds.of("eaabd52e-e9da-479c-9969-d5a1b341ac11"))))))
                ;
    }

    private static void component62(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Package Discontinue Date", PublicIds.of("59b0807d-7d1c-4892-87f6-ce8ad17a9d25")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("4d680921-9ee6-4ebe-93db-69f80feac34a"), KernelConcept.ENGLISH_LANGUAGE, "Package Discontinue Date", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("b391089a-a5be-495a-bd03-181b94652b13"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device Package Identifier", PublicIds.of("eaabd52e-e9da-479c-9969-d5a1b341ac11"))))))
                ;
    }

    private static void component63(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Package Quantity", PublicIds.of("a74295b3-8284-43c0-8e16-9fb730574284")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("11614d0a-a6fd-44bd-8c65-e1223a990eda"), KernelConcept.ENGLISH_LANGUAGE, "Package Quantity", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("60db6030-fe61-4e09-8316-bc1e7822a2e1"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device Package Identifier", PublicIds.of("eaabd52e-e9da-479c-9969-d5a1b341ac11"))))))
                ;
    }

    private static void component64(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Package Status", PublicIds.of("436c708a-9b67-43b6-a35f-7cdf759ca116")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("55eceb43-538c-4ab7-b75d-fe61649cc0a5"), KernelConcept.ENGLISH_LANGUAGE, "Package Status", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("c36a61bc-a5c4-4dfd-bfe6-d404f74e3dfb"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device Package Identifier", PublicIds.of("eaabd52e-e9da-479c-9969-d5a1b341ac11"))))))
                ;
    }

    private static void component65(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Package Type", PublicIds.of("51659769-790b-486b-90a9-1609208e7fe8")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("50542421-e262-4422-b5de-0e4ff1fec8c6"), KernelConcept.ENGLISH_LANGUAGE, "Package Type", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("70c5dd9d-d5ba-4e0c-ac54-059e025a6a5d"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Device Package Identifier", PublicIds.of("eaabd52e-e9da-479c-9969-d5a1b341ac11"))))))
                ;
    }

    private static void component66(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Device Sterile", PublicIds.of("6dc15cbf-e21c-4997-8bf6-60304a1ab862")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("ac3ba68d-b5ff-47db-b3df-d870976a8bdf"), KernelConcept.ENGLISH_LANGUAGE, "Device Sterile", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("7ee7f5f2-1a93-4afd-bca5-483c0e73b603"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component67(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Distribution Status", PublicIds.of("e71354c5-3e0b-484b-8bca-3f01c198a47f")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("ec1d99e5-47e5-4f51-a0a1-9ab9fc149a37"), KernelConcept.ENGLISH_LANGUAGE, "Distribution Status", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("a386285e-12bd-40b7-9f95-bd753c049d7c"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component68(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("In Commercial Distribution", PublicIds.of("3e64db9f-2c20-45d3-9290-331cf335806d")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("8d6d8056-0c88-4ef5-ac51-cb3b45a6de7a"), KernelConcept.ENGLISH_LANGUAGE, "In Commercial Distribution", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("588cfc0d-a0d1-4068-9bc8-8cf84f8fa0e0"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Distribution Status", PublicIds.of("e71354c5-3e0b-484b-8bca-3f01c198a47f"))))))
                ;
    }

    private static void component69(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Not In Commercial Distribution", PublicIds.of("34b0d085-4d03-4a05-bba0-5d176c1e1a8a")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("f4f18494-c162-48cb-8904-8f266fcc25d3"), KernelConcept.ENGLISH_LANGUAGE, "Not In Commercial Distribution", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("f199c7ef-1313-4bca-a360-bcca6654f7e9"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Distribution Status", PublicIds.of("e71354c5-3e0b-484b-8bca-3f01c198a47f"))))))
                ;
    }

    private static void component70(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Direct Marketing Exempt", PublicIds.of("57379f0a-b6a0-4f09-b939-123b57763932")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("4b04f9c8-c048-46a3-9ee9-b1b9a0561df8"), KernelConcept.ENGLISH_LANGUAGE, "Direct Marketing Exempt", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("2bdc515f-cb76-45ca-8147-14d18dd64751"), KernelConcept.ENGLISH_LANGUAGE, "DM Exempt", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("9341d1e7-53ba-4add-acd3-34bbdc5391bf"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component71(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Jurisdiction", PublicIds.of("581a9546-abb8-4772-826f-97858b3e21f7")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("ed3d3de7-71ee-45c8-a503-6ad1859a1905"), KernelConcept.ENGLISH_LANGUAGE, "Jurisdiction", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("9961162c-bfbc-45d5-a45b-f40de2a13c01"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.PHENOMENON))))
                ;
    }

    private static void component72(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("United States of America", PublicIds.of("b3a01247-bc8b-4be6-9bb0-cd8bcf3e751a")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("5439b1b0-c519-402d-8fe1-6bec6b76afb0"), KernelConcept.ENGLISH_LANGUAGE, "United States of America", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("a75bf8d4-43bd-4467-9e87-10f006c14134"), KernelConcept.ENGLISH_LANGUAGE, "USA", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("c90bb4da-888a-4a26-aa72-371255fa9be7"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("Jurisdiction", PublicIds.of("581a9546-abb8-4772-826f-97858b3e21f7"))))))
                ;
    }

    private static void component73(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Labeled By", PublicIds.of("87198382-0952-423c-885b-b86ba827df87")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("51a1da27-9a96-43b6-8d05-5bb59b5bd706"), KernelConcept.ENGLISH_LANGUAGE, "Labeled By", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("a79847c0-1087-4213-adc1-6012a0eda9a7"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component74(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Labeled Contains NRL", PublicIds.of("3ae4e461-790e-4fa2-a90a-7b21454f9e48")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("3bebee7b-4482-4d73-a8ea-ff2cb55c8a76"), KernelConcept.ENGLISH_LANGUAGE, "Labeled Contains NRL", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("db367fb9-7574-4e1f-bb05-f91d4e0d5e7e"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component75(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Labeled No NRL", PublicIds.of("2574c89d-bb4b-45ed-9103-7d3ff60bba4f")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("39122ecb-6e9f-460b-a11d-e62926eaf554"), KernelConcept.ENGLISH_LANGUAGE, "Labeled No NRL", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("bf9409d3-4f4b-4867-9844-f5afe2321b29"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component76(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("MRI Safety Status", PublicIds.of("c4bee651-e4c0-44a0-813b-82a869c2a7af")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("404574d1-e13f-41a1-a5ff-b331c8f28f74"), KernelConcept.ENGLISH_LANGUAGE, "MRI Safety Status", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("e2ac422e-3bda-4707-a71e-4b8e18ae53a6"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component77(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Labeling Does Not Contain MRI Safety Information", PublicIds.of("12e886ab-4cbf-40ff-981e-b728aabedb47")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("45d21dd0-9c77-492a-8625-24a07c4a621e"), KernelConcept.ENGLISH_LANGUAGE, "Labeling Does Not Contain MRI Safety Information", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("d3172633-b3f3-42a4-ac42-b2432cbb53a2"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("MRI Safety Status", PublicIds.of("c4bee651-e4c0-44a0-813b-82a869c2a7af"))))))
                ;
    }

    private static void component78(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("MR Conditional", PublicIds.of("9741d440-e708-4522-8aa5-755f7942d618")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("eebe6ac6-91de-4744-a6c2-2f424ff754ff"), KernelConcept.ENGLISH_LANGUAGE, "MR Conditional", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("665c9a91-91e1-453a-a8e1-8637abfcf262"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("MRI Safety Status", PublicIds.of("c4bee651-e4c0-44a0-813b-82a869c2a7af"))))))
                ;
    }

    private static void component79(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("MR Safe", PublicIds.of("25c434c9-bf25-4d6e-9950-fc0cf0b0a286")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("ec26c8fb-0058-42e3-b771-fd41f83c748f"), KernelConcept.ENGLISH_LANGUAGE, "MR Safe", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("4b5fdab0-35e5-4e18-83a2-78bfd015a3b0"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("MRI Safety Status", PublicIds.of("c4bee651-e4c0-44a0-813b-82a869c2a7af"))))))
                ;
    }

    private static void component80(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("MR Unsafe", PublicIds.of("eeec0f05-c2cf-4f50-af7a-6262ede6bba9")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("7428a56d-2dd2-42bc-af49-6af438490952"), KernelConcept.ENGLISH_LANGUAGE, "MR Unsafe", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("dca4a2ff-ae5a-4478-bb99-329b85998e8a"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("MRI Safety Status", PublicIds.of("c4bee651-e4c0-44a0-813b-82a869c2a7af"))))))
                ;
    }

    private static void component81(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("Over The Counter", PublicIds.of("4e77f0a3-ec07-4656-854e-8d9d37657fc0")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("b50d4809-907f-443c-8ce0-8dcf3e4f6e1e"), KernelConcept.ENGLISH_LANGUAGE, "Over The Counter", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("0a5141df-fe39-42de-8334-5a770459ec94"), KernelConcept.ENGLISH_LANGUAGE, "OTC", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.REGULAR_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("5ac351c1-dff3-40f0-8e17-67e58b7d3bad"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(EntityProxy.Concept.make("GUDID Model Concepts", PublicIds.of("0cc45825-79d1-445d-ba47-cbf9e4edc57a"))))))
                ;
    }

    private static void component82(KnowledgeSet set, ActiveStamp stamp) {
        set.pattern("GMDN Terms Pattern", PublicIds.of("5b8fbc02-465b-4b7c-bf12-f11a8e87db4a")).at(stamp)
                .meaning(EntityProxy.Concept.make("GMDN Terms", PublicIds.of("73257f7e-da60-4f6e-9459-e8cc6e6f8312"))).purpose(EntityProxy.Concept.make("GMDN Terms", PublicIds.of("73257f7e-da60-4f6e-9459-e8cc6e6f8312"))).field(EntityProxy.Concept.make("GMDN Terms", PublicIds.of("73257f7e-da60-4f6e-9459-e8cc6e6f8312")), EntityProxy.Concept.make("GMDN Terms", PublicIds.of("73257f7e-da60-4f6e-9459-e8cc6e6f8312")), KernelConcept.COMPONENT_ID_SET_FIELD)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("73c9b8d3-cab4-4b5f-b7e3-3845dfea383f"), KernelConcept.ENGLISH_LANGUAGE, "GMDN Terms Pattern", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                ;
    }

    private static void component83(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("GMDN Terms", PublicIds.of("73257f7e-da60-4f6e-9459-e8cc6e6f8312")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("ddc40f51-2249-49e2-ad02-1e8bcd27cb1c"), KernelConcept.ENGLISH_LANGUAGE, "GMDN Terms", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("fc9553a6-58c7-47bd-8dfc-e68fb8b2aee3"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.PHENOMENON))))
                ;
    }

    private static void component84(KnowledgeSet set, ActiveStamp stamp) {
        set.concept("GMDN Code", PublicIds.of("c762b8a3-a299-48ef-9e57-1d3565ad772d")).at(stamp)
                .semantic(KernelPattern.DESCRIPTION_PATTERN, PublicIds.of("94de053a-52a4-4a3a-a56e-2ceb9f967ca0"), KernelConcept.ENGLISH_LANGUAGE, "GMDN Code", KernelConcept.DESCRIPTION_NOT_CASE_SENSITIVE, KernelConcept.FULLY_QUALIFIED_NAME_DESCRIPTION_TYPE)
                .statedAxioms(PublicIds.of("99b468eb-5075-46ed-804b-443f58732a37"), leb -> leb.NecessarySet(leb.And(leb.ConceptAxiom(KernelConcept.IDENTIFIER_SOURCE))))
                ;
    }
}
