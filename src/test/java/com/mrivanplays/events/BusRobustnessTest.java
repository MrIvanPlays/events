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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class BusRobustnessTest {

    static final ListenerIdentifier ID = DummyIdentifier.INSTANCE;
    static final ScheduledExecutorService executor = Executors.newScheduledThreadPool(4);

    @AfterAll
    static void shutdown() {
        executor.shutdown();
    }

    static <T> T await(CompletableFuture<T> future) throws Exception {
        return future.get(5, TimeUnit.SECONDS);
    }

    // --- listener throwing instead of resuming ---

    @Test
    void sequentialThrowingListenerSyncBus() throws Exception {
        CatchExceptionLogger logger = new CatchExceptionLogger();
        EventBus bus = EventBus.createSyncEventBus(logger);
        bus.registerListener(ID, TestEvent.class, EventListener.Priority.FIRST, (e, c) -> {
            throw new IllegalStateException("boom");
        });
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        TestEvent event = await(bus.fire(new TestEvent()));

        Assertions.assertEquals(1, event.called.get());
        Assertions.assertEquals(1, logger.caught.size());
        Assertions.assertInstanceOf(
                IllegalStateException.class, logger.caught.getFirst().getCause());
    }

    @Test
    void sequentialThrowingListenerAsyncBus() throws Exception {
        CatchExceptionLogger logger = new CatchExceptionLogger();
        EventBus bus = EventBus.createAsyncEventBus(executor, logger);
        bus.registerListener(ID, TestEvent.class, EventListener.Priority.FIRST, (e, c) -> {
            throw new IllegalStateException("boom");
        });
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        TestEvent event = await(bus.fire(new TestEvent()));

        Assertions.assertEquals(1, event.called.get());
        Assertions.assertEquals(1, logger.caught.size());
    }

    @Test
    void parallelThrowingListener() throws Exception {
        CatchExceptionLogger logger = new CatchExceptionLogger();
        EventBus bus = EventBus.createAsyncEventBus(executor, logger);
        bus.registerListener(ID, TestEvent.class, (e, c) -> {
            throw new IllegalStateException("boom");
        });
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        TestEvent event = await(bus.fireParallel(new TestEvent()));

        Assertions.assertEquals(1, event.called.get());
        Assertions.assertEquals(1, logger.caught.size());
    }

    @Test
    void throwAfterResumeIsLoggedOnce() throws Exception {
        CatchExceptionLogger logger = new CatchExceptionLogger();
        EventBus bus = EventBus.createSyncEventBus(logger);
        bus.registerListener(ID, TestEvent.class, EventListener.Priority.FIRST, (e, c) -> {
            c.resume();
            throw new IllegalStateException("boom");
        });
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        TestEvent event = await(bus.fire(new TestEvent()));

        Assertions.assertEquals(1, event.called.get());
        Assertions.assertEquals(1, logger.caught.size());
        Assertions.assertInstanceOf(
                IllegalStateException.class, logger.caught.getFirst().getCause());
    }

    // --- double resume ---

    @Test
    void sequentialDoubleResumeWhileRunning() throws Exception {
        CatchExceptionLogger logger = new CatchExceptionLogger();
        EventBus bus = EventBus.createSyncEventBus(logger);
        bus.registerListener(ID, TestEvent.class, EventListener.Priority.FIRST, (e, c) -> {
            c.resume();
            c.resume();
        });
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        TestEvent event = await(bus.fire(new TestEvent()));

        Assertions.assertEquals(1, event.called.get());
        Assertions.assertEquals(1, logger.count(IllegalStateException.class));
    }

    @Test
    void sequentialDoubleResumeAfterSuspend() throws Exception {
        CatchExceptionLogger logger = new CatchExceptionLogger();
        EventBus bus = EventBus.createAsyncEventBus(executor, logger);
        bus.registerListener(ID, TestEvent.class, EventListener.Priority.FIRST, (e, c) -> {
            executor.schedule(
                    () -> {
                        c.resume();
                        c.resume();
                    },
                    50,
                    TimeUnit.MILLISECONDS);
        });
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        TestEvent event = await(bus.fire(new TestEvent()));
        Thread.sleep(100); // give a wrongly continued chain a chance to call the listener again

        Assertions.assertEquals(1, event.called.get());
        Assertions.assertEquals(1, logger.count(IllegalStateException.class));
    }

    @Test
    void parallelDoubleResumeDoesNotCompleteEarly() throws Exception {
        CatchExceptionLogger logger = new CatchExceptionLogger();
        EventBus bus = EventBus.createAsyncEventBus(executor, logger);
        bus.registerListener(ID, TestEvent.class, (e, c) -> {
            c.resume();
            c.resume();
        });
        bus.registerListener(
                ID,
                TestEvent.class,
                (e, c) -> executor.schedule(
                        () -> {
                            e.called.incrementAndGet();
                            c.resume();
                        },
                        200,
                        TimeUnit.MILLISECONDS));

        TestEvent event = await(bus.fireParallel(new TestEvent()));

        Assertions.assertEquals(1, event.called.get());
        Assertions.assertEquals(1, logger.count(IllegalStateException.class));
    }

    // --- recursion / threading ---

    @Test
    void manyListenersDoNotOverflowStack() throws Exception {
        EventBus bus = EventBus.createSyncEventBus(new CatchExceptionLogger());
        int amount = 100_000;
        for (int i = 0; i < amount; i++) {
            bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());
        }

        TestEvent event = await(bus.fire(new TestEvent()));

        Assertions.assertEquals(amount, event.called.get());
    }

    @Test
    void asyncResumeContinuesChain() throws Exception {
        EventBus bus = EventBus.createSyncEventBus(new CatchExceptionLogger());
        bus.registerListener(ID, TestEvent.class, EventListener.Priority.FIRST, (e, c) -> {
            executor.schedule(c::resume, 50, TimeUnit.MILLISECONDS);
        });
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        CompletableFuture<TestEvent> future = bus.fire(new TestEvent());
        Assertions.assertFalse(future.isDone());

        Assertions.assertEquals(1, await(future).called.get());
    }

    @Test
    void asyncResumeContinuesOnBusExecutor() throws Exception {
        try (ExecutorService busExecutor = Executors.newSingleThreadExecutor(r -> new Thread(r, "bus"))) {
            EventBus bus = EventBus.createAsyncEventBus(busExecutor, new CatchExceptionLogger());
            AtomicReference<String> thread = new AtomicReference<>();
            bus.registerListener(ID, TestEvent.class, EventListener.Priority.FIRST, (e, c) -> {
                executor.schedule(c::resume, 50, TimeUnit.MILLISECONDS);
            });
            bus.registerListener(
                    ID,
                    TestEvent.class,
                    (TestEvent e) -> thread.set(Thread.currentThread().getName()));

            await(bus.fire(new TestEvent()));

            Assertions.assertEquals("bus", thread.get());
        }
    }

    @Test
    void rejectedContinuationCompletesExceptionally() throws Exception {
        AtomicReference<Continuation> suspended = new AtomicReference<>();
        ExecutorService busExecutor = Executors.newSingleThreadExecutor();
        EventBus bus = EventBus.createAsyncEventBus(busExecutor, new CatchExceptionLogger());
        bus.registerListener(ID, TestEvent.class, EventListener.Priority.FIRST, (e, c) -> suspended.set(c));
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        TestEvent event = new TestEvent();
        CompletableFuture<TestEvent> future = bus.fire(event);
        busExecutor.shutdown();
        Assertions.assertTrue(busExecutor.awaitTermination(5, TimeUnit.SECONDS));
        suspended.get().resume();

        ExecutionException e = Assertions.assertThrows(ExecutionException.class, () -> await(future));
        Assertions.assertInstanceOf(RejectedExecutionException.class, e.getCause());
        Assertions.assertEquals(0, event.called.get());
    }

    @Test
    void callOrderIsPriorityThenRegistration() throws Exception {
        EventBus bus = EventBus.createSyncEventBus(new CatchExceptionLogger());
        List<String> calls = new ArrayList<>();
        short[] priorities = {0, 64, 32, 64, 0, 32};
        for (int i = 0; i < priorities.length; i++) {
            String name = priorities[i] + "#" + i;
            bus.registerListener(ID, TestEvent.class, priorities[i], (TestEvent e) -> calls.add(name));
        }

        await(bus.fire(new TestEvent()));
        Assertions.assertEquals(List.of("64#1", "64#3", "32#2", "32#5", "0#0", "0#4"), calls);

        calls.clear();
        bus.unregisterListener(ID, TestEvent.class, (short) 32);
        await(bus.fire(new TestEvent()));
        Assertions.assertEquals(List.of("64#1", "64#3", "0#0", "0#4"), calls);
    }

    @Test
    void syncBusFireParallelRunsOnCallerThread() throws Exception {
        EventBus bus = EventBus.createSyncEventBus(new CatchExceptionLogger());
        AtomicReference<Thread> thread = new AtomicReference<>();
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> thread.set(Thread.currentThread()));

        CompletableFuture<TestEvent> future = bus.fireParallel(new TestEvent());

        Assertions.assertTrue(future.isDone());
        Assertions.assertSame(Thread.currentThread(), thread.get());
    }

    @Test
    void noListeners() throws Exception {
        EventBus bus = EventBus.createSyncEventBus(new CatchExceptionLogger());
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> {});
        bus.unregisterListeners(ID);

        Assertions.assertTrue(bus.fire(new TestEvent()).isDone());
        Assertions.assertTrue(bus.fireParallel(new TestEvent()).isDone());
    }

    // --- failures outside listeners ---

    @Test
    void rejectedExecution() throws Exception {
        CatchExceptionLogger logger = new CatchExceptionLogger();
        EventBus bus = EventBus.createAsyncEventBus(
                _ -> {
                    throw new RejectedExecutionException("rejected");
                },
                logger);
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        ExecutionException sequential =
                Assertions.assertThrows(ExecutionException.class, () -> await(bus.fire(new TestEvent())));
        Assertions.assertInstanceOf(RejectedExecutionException.class, sequential.getCause());

        TestEvent event = await(bus.fireParallel(new TestEvent()));
        Assertions.assertEquals(0, event.called.get());
        Assertions.assertEquals(1, logger.caught.size());

        bus.fireAndForget(new TestEvent());
        Assertions.assertEquals(2, logger.caught.size());
    }

    @Test
    void throwingLoggerDoesNotBreakFire() throws Exception {
        EventBus bus = EventBus.createAsyncEventBus(executor, _ -> {
            throw new IllegalStateException("logger is broken (expected by test)");
        });
        bus.registerListener(ID, TestEvent.class, EventListener.Priority.FIRST, (e, c) -> {
            executor.schedule(
                    () -> c.resumeWithException(new RuntimeException("expected by test")), 50, TimeUnit.MILLISECONDS);
        });
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        Assertions.assertEquals(1, await(bus.fire(new TestEvent())).called.get());
    }
}
