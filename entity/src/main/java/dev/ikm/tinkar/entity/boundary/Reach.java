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
package dev.ikm.tinkar.entity.boundary;

import java.util.Locale;
import java.util.Optional;

/**
 * How far data travels: who else gets it, decided by the module it is written under
 * (IKE-Network/ike-issues#1313; ruled by KEC on 2026-12-07, after the knowledge, shared and local
 * kinds of {@code design-2026-11-22-knowledge-shared-local}). There are three reaches, and they are
 * ordered: {@link #LOCAL} data stays in this copy of the knowledge base, {@link #SHARED} data goes
 * to every copy that syncs it, and {@link #UBIQUITOUS} data is in every copy of this knowledge base
 * and every release of it.
 *
 * <p>Data refers only to data whose reach covers its own ({@link #mayReferTo}), so a reference
 * resolves wherever the data that makes it travels. Whether local data is saved in a file is not a
 * reach: it decides where the data's record is, not who gets it ({@link Residence}).
 *
 * <p>Ubiquitous data was called knowledge until 2026-12-07; "knowledge" now means content again.
 */
public enum Reach {

    /** Kept in this copy of the knowledge base alone, a kind of {@code KernelConcept.LOCAL_MODULE}: it never syncs. */
    LOCAL,

    /** Synced with the knowledge base in change sets of its own, a kind of {@code KernelConcept.SHARED_MODULE}. */
    SHARED,

    /**
     * In every copy of this knowledge base and every release of it: every module that is a kind of
     * none of the parents. What every copy holds cannot be recalled, so it is never removed; it still
     * takes new versions and can be retired.
     */
    UBIQUITOUS;

    /**
     * Whether data of this reach may refer to data of another: only to data that reaches at least as
     * far, so that a reference resolves wherever the data that makes it goes.
     *
     * @param target the reach of the data referred to
     * @return whether the reference is allowed by reach
     */
    public boolean mayReferTo(Reach target) {
        return target.compareTo(this) >= 0;
    }

    /** @return the reach in words, for messages: local, shared or ubiquitous */
    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * Reads a reach by its name, including the kinds of data recorded before 2026-12-07:
     * {@code KNOWLEDGE} is {@link #UBIQUITOUS}, and {@code FILE}, {@code EPHEMERAL} and
     * {@code INSTANCE} are {@link #LOCAL}. {@link Residence#named} keeps whether a file is the record.
     *
     * @param name the recorded name
     * @return the reach, or empty when the name is none of them
     */
    public static Optional<Reach> named(String name) {
        return Residence.named(name).map(Residence::reach);
    }
}
