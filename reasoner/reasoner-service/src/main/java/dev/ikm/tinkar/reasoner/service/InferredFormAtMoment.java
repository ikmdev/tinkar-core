/*
 * Copyright © 2026 IKE Network (support@ike.network)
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

/**
 * A result the reasoner did not write where it was made, because the view already reads a form
 * of that kind at the very path and time of the result: an input's own derived form, or the result
 * of an earlier run there that differs. A second version at that position would give one semantic
 * two versions at one position, which the reading of versions cannot order.
 *
 * <p>The form already there is left as it is, and the result is reported with how it differs
 * (KEC's ruling, 2026-12-12). With the fix-up option the result is also written on the same path a
 * minute after, unless a stated definition changes within that minute, on any path: the result
 * would then follow a change it was not made for.
 *
 * @param conceptNid the concept the result is for
 * @param kind       which result: {@link Kind#DEFINITION}, {@link Kind#NAVIGATION} or {@link Kind#EQUIVALENCE}
 * @param authorNid  the author of the form already there
 * @param difference how the reasoner's result differs from the form already there, in words
 * @param outcome    what was done
 */
public record InferredFormAtMoment(long conceptNid, Kind kind, long authorNid, String difference, Outcome outcome) {

    /** The kind of result. */
    public enum Kind {
        /** The inferred definition. */
        DEFINITION,
        /** The inferred parents and children. */
        NAVIGATION,
        /** The concepts it is equivalent to. */
        EQUIVALENCE
    }

    /** What the writer did with the result. */
    public enum Outcome {
        /** The form already there is left, and the result is not written. */
        LEFT,
        /** The form already there is left, and the result is written a minute after. */
        WRITTEN_A_MINUTE_AFTER,
        /** The form already there is left, and a minute after there is already the version a fix-up wrote. */
        ALREADY_WRITTEN_A_MINUTE_AFTER,
        /** The form already there is left; the fix-up option was set, but a stated definition changes within the minute. */
        LEFT_CHANGE_WITHIN_THE_MINUTE
    }
}
