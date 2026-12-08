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
 * Where the data written under a module resides: its {@link Reach}, and whether its record is a
 * file outside the knowledge base (IKE-Network/ike-issues#1313; ruled by KEC on 2026-12-07). Both are
 * read from the module's place in the taxonomy ({@link ModuleResidence}): a kind of the Shared module
 * is shared, a kind of the Local module is local, and a kind of the File module, itself a kind of the
 * Local module, is local data saved in a file.
 *
 * <p>The reach answers who gets the data and what it may refer to. Being saved in a file answers how
 * long Komet's copy lives: a copy of data saved in a file is read from the file, dropped when the
 * knowledge base next opens, and read again when the file is next opened, while other data has no
 * record but the knowledge base. So data saved in a file and other local data do not refer to each
 * other ({@link #mayReferTo}): one side would be missing after the next opening. Only local data is
 * saved in a file; a shared document whose file is on this computer is shared data, and that its file
 * is here is a fact of this computer, not of its module.
 *
 * @param reach       how far the data travels
 * @param savedInFile whether the data's record is a file outside the knowledge base; only local data is
 */
public record Residence(Reach reach, boolean savedInFile) {

    /** Data in every copy of the knowledge base. */
    public static final Residence UBIQUITOUS = new Residence(Reach.UBIQUITOUS, false);

    /** Data synced in change sets of its own. */
    public static final Residence SHARED = new Residence(Reach.SHARED, false);

    /** Local data with no record but this knowledge base. */
    public static final Residence LOCAL = new Residence(Reach.LOCAL, false);

    /** Local data saved in a file outside the knowledge base. */
    public static final Residence SAVED_IN_FILE = new Residence(Reach.LOCAL, true);

    /**
     * @param reach       how far the data travels
     * @param savedInFile whether the data's record is a file outside the knowledge base
     * @throws IllegalArgumentException when data that is not local is said to be saved in a file
     */
    public Residence {
        if (savedInFile && reach != Reach.LOCAL) {
            throw new IllegalArgumentException("Only local data is saved in a file, not " + reach.word() + " data");
        }
    }

    /**
     * The residence of data of a reach that is not saved in a file.
     *
     * @param reach the reach
     * @return its residence
     */
    public static Residence of(Reach reach) {
        return switch (reach) {
            case LOCAL -> LOCAL;
            case SHARED -> SHARED;
            case UBIQUITOUS -> UBIQUITOUS;
        };
    }

    /** @return whether the data never syncs with the knowledge base, saved in a file or not */
    public boolean local() {
        return reach == Reach.LOCAL;
    }

    /**
     * Whether data residing here may refer to data residing there: only to data that reaches at least as far
     * ({@link Reach#mayReferTo}), and not between local data saved in a file and other local data, since
     * a copy of data saved in a file is dropped at every opening.
     *
     * @param target where the data referred to resides
     * @return whether the reference is allowed
     */
    public boolean mayReferTo(Residence target) {
        return reach.mayReferTo(target.reach) && !crossesAFile(target);
    }

    /**
     * Whether a reference from data residing here to data residing there joins local data saved in a file to
     * other local data.
     *
     * @param target where the data referred to resides
     * @return whether it crosses a file's edge
     */
    public boolean crossesAFile(Residence target) {
        return reach == Reach.LOCAL && target.reach == Reach.LOCAL && savedInFile != target.savedInFile;
    }

    /** @return the data in words, for messages: ubiquitous data, shared data, local data, or local data saved in a file */
    public String data() {
        return savedInFile ? "local data saved in a file" : reach.word() + " data";
    }

    /**
     * The residence's name as a manifest records it: the reach's word, or {@code file} for local data
     * saved in a file, as the kinds of data were recorded before 2026-12-07; {@link #named} reads it back.
     *
     * @return the name
     */
    public String recordedName() {
        return savedInFile ? "file" : reach.word();
    }

    /**
     * Reads a residence by its name, as a scope manifest records it, including the kinds of data
     * recorded before 2026-12-07: {@code KNOWLEDGE} is ubiquitous, {@code FILE} and {@code EPHEMERAL}
     * are local data saved in a file, and {@code INSTANCE} is local.
     *
     * @param name the recorded name
     * @return the residence, or empty when the name is none of them
     */
    public static Optional<Residence> named(String name) {
        return switch (name.strip().toUpperCase(Locale.ROOT)) {
            case "UBIQUITOUS", "KNOWLEDGE" -> Optional.of(UBIQUITOUS);
            case "SHARED" -> Optional.of(SHARED);
            case "LOCAL", "INSTANCE" -> Optional.of(LOCAL);
            case "FILE", "EPHEMERAL" -> Optional.of(SAVED_IN_FILE);
            default -> Optional.empty();
        };
    }
}
