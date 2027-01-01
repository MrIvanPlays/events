/*
 * Copyright (c) 2027 Ivan Pekov and Contributors
 *
 * This file is part of events.
 *
 * Licensed under the MIT License.
 * See the LICENSE file in the project root for details.
 *
 * SPDX-License-Identifier: MIT
 */

package com.mrivanplays.events;

import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class ParallelCallTest {

    static EventBus bus = EventBus.createAsyncEventBus(
            Executors.newFixedThreadPool(5), ExceptionLogger.from(Logger.getLogger("ParallelCallTest")));
    static Consumer<TestEvent> listener = e -> e.called.incrementAndGet();

    @BeforeAll
    static void init() {
        final DummyIdentifier identifier = DummyIdentifier.INSTANCE;
        bus.registerListener(identifier, TestEvent.class, listener);
        bus.registerListener(identifier, TestEvent.class, EventListener.Priority.LAST, listener);
        bus.registerListener(identifier, TestEvent.class, (e, c) -> {
            e.called.incrementAndGet();
            e.parallel.set(c.isParallel());
            c.resume();
        });
    }

    @Test
    void testParallelCall() {
        TestEvent event = bus.fireParallel(new TestEvent()).join();

        Assertions.assertEquals(3, event.called.get());
        Assertions.assertTrue(event.parallel.get());
    }
}
