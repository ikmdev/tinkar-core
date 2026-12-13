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
package dev.ikm.tinkar.common.bind;

import dev.ikm.tinkar.common.bind.annotations.axioms.ParentConcept;
import dev.ikm.tinkar.common.bind.annotations.axioms.ParentConcepts;
import dev.ikm.tinkar.common.bind.annotations.axioms.ParentProxies;
import dev.ikm.tinkar.common.bind.annotations.axioms.ParentProxy;
import dev.ikm.tinkar.common.bind.annotations.publicid.PublicIdAnnotation;
import dev.ikm.tinkar.common.bind.annotations.publicid.UuidAnnotation;
import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.common.util.uuid.UuidT5Generator;
import org.eclipse.collections.api.list.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ClassConceptBindingParentsTest {

    static final String PROXY_UUID = "11111111-1111-1111-1111-111111111111";
    static final String PROXY_SECOND_UUID = "22222222-2222-2222-2222-222222222222";
    static final String OTHER_PROXY_UUID = "33333333-3333-3333-3333-333333333333";
    static final String ANNOTATED_PARENT_UUID = "44444444-4444-4444-4444-444444444444";

    static class NoParentAnnotations implements ClassConceptBinding {
    }

    enum NoParentAnnotationsEnum implements EnumConceptBinding {
        SOLO;
    }

    // A single repeatable annotation is directly present, not wrapped in its container.
    @ParentProxy(parentName = "Proxy parent",
            parentPublicId = @PublicIdAnnotation({@UuidAnnotation(PROXY_UUID), @UuidAnnotation(PROXY_SECOND_UUID)}))
    static class SingleProxyChild implements ClassConceptBinding {
    }

    // Two repetitions compile into the ParentProxies container annotation.
    @ParentProxy(parentName = "Proxy parent",
            parentPublicId = @PublicIdAnnotation(@UuidAnnotation(PROXY_UUID)))
    @ParentProxy(parentName = "Other proxy parent",
            parentPublicId = @PublicIdAnnotation(@UuidAnnotation(OTHER_PROXY_UUID)))
    static class RepeatedProxyChild implements ClassConceptBinding {
    }

    @PublicIdAnnotation(@UuidAnnotation(ANNOTATED_PARENT_UUID))
    static class AnnotatedParent implements ClassConceptBinding {
    }

    static class UnannotatedParent implements ClassConceptBinding {
    }

    @ParentConcept(AnnotatedParent.class)
    static class SingleConceptChild implements ClassConceptBinding {
    }

    @ParentConcept(UnannotatedParent.class)
    static class ConceptChildOfUnannotated implements ClassConceptBinding {
    }

    @ParentProxy(parentName = "Proxy parent",
            parentPublicId = @PublicIdAnnotation(@UuidAnnotation(PROXY_UUID)))
    @ParentConcept(AnnotatedParent.class)
    static class BothKindsChild implements ClassConceptBinding {
    }

    enum ConceptChildEnum implements EnumConceptBinding {
        @ParentConcept(AnnotatedParent.class)
        CHILD;
    }

    @Test
    public void neitherAnnotationYieldsEmptyList() {
        assertTrue(new NoParentAnnotations().parents().isEmpty());
        assertTrue(NoParentAnnotationsEnum.SOLO.parents().isEmpty());
        assertTrue(ClassConceptBinding.parents((ParentProxies) null, (ParentConcepts) null).isEmpty());
    }

    @Test
    public void singleParentProxy() {
        ImmutableList<PublicId> parents = new SingleProxyChild().parents();
        assertEquals(1, parents.size());
        assertArrayEquals(new UUID[]{UUID.fromString(PROXY_UUID), UUID.fromString(PROXY_SECOND_UUID)},
                parents.get(0).asUuidArray());
    }

    @Test
    public void repeatedParentProxies() {
        ImmutableList<PublicId> parents = new RepeatedProxyChild().parents();
        assertEquals(2, parents.size());
        assertArrayEquals(new UUID[]{UUID.fromString(PROXY_UUID)}, parents.get(0).asUuidArray());
        assertArrayEquals(new UUID[]{UUID.fromString(OTHER_PROXY_UUID)}, parents.get(1).asUuidArray());
    }

    @Test
    public void containerAnnotationsThroughStaticHelper() {
        ImmutableList<PublicId> parents = ClassConceptBinding.parents(
                RepeatedProxyChild.class.getAnnotation(ParentProxies.class),
                RepeatedProxyChild.class.getAnnotation(ParentConcepts.class));
        assertEquals(2, parents.size());
    }

    @Test
    public void singleParentConceptWithAnnotatedParent() {
        ImmutableList<PublicId> parents = new SingleConceptChild().parents();
        assertEquals(1, parents.size());
        assertArrayEquals(new UUID[]{UUID.fromString(ANNOTATED_PARENT_UUID)}, parents.get(0).asUuidArray());
        assertEquals(new AnnotatedParent().publicId(), parents.get(0));
    }

    @Test
    public void parentConceptWithoutPublicIdAnnotationFallsBackToT5() {
        ImmutableList<PublicId> parents = new ConceptChildOfUnannotated().parents();
        assertEquals(1, parents.size());
        assertArrayEquals(new UUID[]{
                        UuidT5Generator.get(ClassConceptBinding.uuidNameSpace, UnannotatedParent.class.getName())},
                parents.get(0).asUuidArray());
        assertEquals(new UnannotatedParent().publicId(), parents.get(0));
    }

    @Test
    public void proxyAndConceptTogether() {
        ImmutableList<PublicId> parents = new BothKindsChild().parents();
        assertEquals(2, parents.size());
        assertArrayEquals(new UUID[]{UUID.fromString(PROXY_UUID)}, parents.get(0).asUuidArray());
        assertArrayEquals(new UUID[]{UUID.fromString(ANNOTATED_PARENT_UUID)}, parents.get(1).asUuidArray());
    }

    @Test
    public void parentConceptOnEnumConstant() {
        ImmutableList<PublicId> parents = ConceptChildEnum.CHILD.parents();
        assertEquals(1, parents.size());
        assertArrayEquals(new UUID[]{UUID.fromString(ANNOTATED_PARENT_UUID)}, parents.get(0).asUuidArray());
    }
}
