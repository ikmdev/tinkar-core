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

import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.entity.Entity;
import dev.ikm.tinkar.entity.EntityVersion;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.StampEntityVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The commit validator of IKE-Network/ike-issues#1313 (designs {@code design-2026-10-20-instance-data}
 * and {@code design-2026-11-22-knowledge-shared-local}): before a transaction's stamps are
 * finalized, every version it wrote is checked against the boundary between ubiquitous, shared and
 * local data ({@link Reach}).
 *
 * <ul>
 * <li><em>Data refers only to data whose reach covers its own</em> ({@link Reach#mayReferTo}).
 * Ubiquitous data never references shared or local data, and shared data never references local
 * data.</li>
 * <li><em>Data saved in a file stays apart.</em> Local data saved in a file and other local data do
 * not reference each other, since a copy of data saved in a file is dropped at every opening
 * ({@link Residence#crossesAFile}).</li>
 * <li><em>Birth is final.</em> A later version of a component is written under a module of its
 * first version's residence.</li>
 * <li><em>A shared or local pattern holds only its own data.</em> An element of such a pattern is
 * written under a module of the pattern's residence. A ubiquitous pattern may hold elements of any
 * residence, each of its own module's: the names of a local pattern are descriptions.</li>
 * <li><em>Shared and local are disjoint.</em> No module is a kind of both the Shared module and the
 * Local module.</li>
 * </ul>
 *
 * <p>The mode is the system property {@value #MODE_PROPERTY}: {@code fail} (the default since
 * 2026-10-21, when the tinkar-core and komet-claude-plugin suites ran clean under it) refuses the
 * commit with a {@link BoundaryViolationException}, {@code warn} logs what a commit crosses and
 * lets it proceed, and {@code off} skips the check. A value it does not know is read as
 * {@code fail}, so a mistyped setting never loosens the boundary. The check costs nothing
 * until the store holds one of the module parents, since before then every module is
 * ubiquitous and nothing can cross.
 */
public final class CommitBoundary {

    /** The system property that sets the mode: {@code warn}, {@code fail} or {@code off}. */
    public static final String MODE_PROPERTY = "ike.boundary.mode";

    private static final Logger LOG = LoggerFactory.getLogger(CommitBoundary.class);
    private static final int LOGGED = 20;

    /** What the validator does with a violation. */
    public enum Mode { OFF, WARN, FAIL }

    private CommitBoundary() {
    }

    /** @return the mode in force now */
    public static Mode mode() {
        String value = System.getProperty(MODE_PROPERTY, "fail").strip().toUpperCase();
        try {
            return Mode.valueOf(value);
        } catch (IllegalArgumentException e) {
            return Mode.FAIL;
        }
    }

    /** @return whether a commit is checked now: the mode is not off and the store holds a module parent */
    public static boolean active() {
        return mode() != Mode.OFF && ModuleResidence.parentsPresent();
    }

    /**
     * Checks the versions a transaction wrote, and acts by the mode.
     *
     * @param transactionName the transaction's name, for messages
     * @param versions        every version written under the transaction's stamps
     * @return what the versions cross
     * @throws BoundaryViolationException in fail mode, when they cross anything
     */
    public static List<BoundaryViolation> enforce(String transactionName, List<? extends EntityVersion> versions) {
        Mode mode = mode();
        if (mode == Mode.OFF || !ModuleResidence.parentsPresent()) {
            return List.of();
        }
        List<BoundaryViolation> violations = check(versions);
        if (violations.isEmpty()) {
            return violations;
        }
        if (mode == Mode.FAIL) {
            throw new BoundaryViolationException(transactionName, violations);
        }
        LOG.warn("Commit of {} crosses the data boundary (IKE-Network/ike-issues#1313; {}=warn): {}",
                transactionName, MODE_PROPERTY, summary(violations));
        return violations;
    }

    /**
     * Refuses a version that would cross the boundary before it is stored, when others are to get it:
     * a ubiquitous or shared version goes to change sets that are exchanged as soon as it is stored,
     * and one under a STAMP minted with its time is committed at birth, so refusing it at the commit
     * would leave it in the store and in the change set, where the component it refers to is unknown to
     * everyone else (IKE-Network/ike-issues#1313). Local data is checked at the commit alone. Acts in
     * fail mode only; in warn mode the commit reports it.
     *
     * @param transactionName the transaction's name, for the message
     * @param version         the version, not stored yet
     * @throws BoundaryViolationException when it crosses anything
     */
    public static void enforceBeforeStoring(String transactionName, EntityVersion version) {
        if (mode() != Mode.FAIL || !ModuleResidence.parentsPresent()) {
            return;
        }
        if (EntityBoundaries.stampResidence(version.stampNid()).reach() == Reach.LOCAL) {
            return;
        }
        boolean born = EntityBoundaries.read(version.nid()).isEmpty();
        List<BoundaryViolation> violations = new ArrayList<>(check(List.of(version)));
        if (born) {
            violations.removeIf(violation -> violation.rule() == BoundaryViolation.Rule.BIRTH_IS_FINAL);   // born now, under this module
        }
        if (!violations.isEmpty()) {
            throw new BoundaryViolationException(transactionName, violations);
        }
    }

    /**
     * Checks versions against every rule, whatever the mode.
     *
     * @param versions the versions
     * @return what they cross
     */
    public static List<BoundaryViolation> check(List<? extends EntityVersion> versions) {
        List<BoundaryViolation> violations = new ArrayList<>();
        for (EntityVersion version : versions) {
            if (version instanceof StampEntityVersion) {
                continue;
            }
            Entity<?> entity = version.entity();
            PublicId source = entity.publicId();
            ModuleResidence.Resolution module = EntityBoundaries.stampResidence(version.stampNid());
            if (module.conflicting()) {
                violations.add(new BoundaryViolation(BoundaryViolation.Rule.MODULE_UNDER_BOTH_PARENTS, source, null,
                        "its module is a kind of both the Shared module and the Local module"));
            }
            Residence residence = module.residence();
            Residence birth = EntityBoundaries.birthResidence(entity.nid());
            if (!birth.equals(residence)) {
                violations.add(new BoundaryViolation(BoundaryViolation.Rule.BIRTH_IS_FINAL, source, null,
                        "first written as " + birth.data() + ", now under a module of " + residence.data()));
            }
            if (entity instanceof SemanticEntity<?> semantic) {
                Residence pattern = EntityBoundaries.birthResidence(semantic.patternNid());
                if (pattern.reach() != Reach.UBIQUITOUS && !pattern.equals(residence)) {
                    violations.add(new BoundaryViolation(BoundaryViolation.Rule.ELEMENT_OUTSIDE_ITS_PATTERN, source,
                            semantic.publicId(), "an element of a pattern of " + pattern.data() + " written under a module of "
                            + residence.data()));
                }
            }
            References.of(version, (where, target) -> {
                if (target == 0 || target == entity.nid()) {
                    return;
                }
                Residence targetResidence = EntityBoundaries.residenceOf(target);
                if (residence.mayReferTo(targetResidence)) {
                    return;
                }
                BoundaryViolation.Rule rule = residence.crossesAFile(targetResidence)
                        ? BoundaryViolation.Rule.CROSSES_A_FILE : BoundaryViolation.Rule.REFERS_TO_NARROWER_REACH;
                violations.add(new BoundaryViolation(rule, source, publicId(target),
                        residence.data() + " references " + targetResidence.data() + " through its " + where));
            });
        }
        return violations;
    }

    /**
     * The violations in words: how many, and the first few.
     *
     * @param violations the violations
     * @return the summary
     */
    public static String summary(List<BoundaryViolation> violations) {
        String shown = violations.stream().limit(LOGGED).map(BoundaryViolation::toString).collect(Collectors.joining("; "));
        return violations.size() + (violations.size() == 1 ? " violation: " : " violations: ") + shown
                + (violations.size() > LOGGED ? "; …" : "");
    }

    private static PublicId publicId(long nid) {
        return EntityBoundaries.read(nid).<PublicId>map(Entity::publicId).orElse(null);
    }
}
