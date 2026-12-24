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
package dev.ikm.tinkar.entity.transaction;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class TransactionTest {
    /*
    NOTE: method addComponent(long entityNid) is not being used anywhere, but in this Test Class so far.
     */

    @Test
    @Order(1)
    /*
    Test with value Not equals to Zero
     */
    public void testAddComponentNotZero() {

        Transaction transaction = new Transaction();
        long actualEntityNid = 6;
        long expectedEntityNid;

        expectedEntityNid = actualEntityNid;
        transaction.addComponent(actualEntityNid);
        assertEquals(expectedEntityNid, actualEntityNid, "entityNid not equals to 0");
    }

    @Test
    @Order(2)
    /*
    Test expecting Exception
     */
    public void testAddComponentWithZeroFail() {

        Transaction transaction = new Transaction();
        assertThrows(IllegalStateException.class, () -> transaction.addComponent(0));
    }

    @Test
    @Order(3)
    /*
    Test with Negative value
     */
    public void testAddComponentWithNegative() {

        Transaction transaction = new Transaction();
        long actualEntityNid = -1;
        long expectedEntityNid;

        expectedEntityNid = actualEntityNid;
        transaction.addComponent(actualEntityNid);
        assertEquals(expectedEntityNid, actualEntityNid, "entityNid with Negative Values");
    }

    /** One addition a listener heard. */
    private record Heard(Transaction transaction, long component, boolean first) {
    }

    /** Work is heard while it runs, and told whether its transaction held the component before. */
    @Test
    @Order(4)
    public void additionsAreHeardWhileTheWorkRuns() {
        Transaction transaction = new Transaction();
        transaction.addComponent(7);
        List<Heard> heard = new ArrayList<>();
        String answered = Transaction.hearingAdditions((t, nid, first) -> heard.add(new Heard(t, nid, first)), () -> {
            transaction.addComponent(7);
            transaction.addComponent(8);
            transaction.addComponent(8);
            return "done";
        });
        assertEquals("done", answered, "the work's answer is passed on");
        assertEquals(List.of(new Heard(transaction, 7, false), new Heard(transaction, 8, true), new Heard(transaction, 8, false)),
                heard, "a component the transaction already held is heard as not its first addition");
        transaction.addComponent(9);
        assertEquals(3, heard.size(), "nothing is heard once the work is over");
    }

    /** Another thread's additions are heard only when its work was wrapped for the listener. */
    @Test
    @Order(5)
    public void anotherThreadIsHeardOnlyWhenItsWorkIsCarried() throws InterruptedException {
        Transaction transaction = new Transaction();
        List<Heard> heard = Collections.synchronizedList(new ArrayList<>());
        Transaction.hearingAdditions((t, nid, first) -> heard.add(new Heard(t, nid, first)), () -> {
            Supplier<Void> carried = Transaction.heardWith(() -> {
                transaction.addComponent(11);
                return null;
            });
            Thread unheard = new Thread(() -> transaction.addComponent(10));
            Thread heardToo = new Thread(carried::get);
            unheard.start();
            heardToo.start();
            try {
                unheard.join();
                heardToo.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        });
        assertEquals(List.of(new Heard(transaction, 11, true)), heard,
                "a thread that writes at the same time is not taken for the work");
    }

    /** With no listener, wrapping work for another thread changes nothing. */
    @Test
    @Order(6)
    public void workIsNotWrappedWhenNothingListens() {
        Supplier<String> work = () -> "as it was";
        assertSame(work, Transaction.heardWith(work));
    }

}
