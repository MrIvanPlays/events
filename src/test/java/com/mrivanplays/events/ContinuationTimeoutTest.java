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

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ContinuationTimeoutTest {

    static final ListenerIdentifier ID = DummyIdentifier.INSTANCE;
    static final Duration TIMEOUT = Duration.ofMillis(100);
    static final ExecutorService executor = Executors.newFixedThreadPool(2, r -> new Thread(r, "bus"));

    record Logged(Throwable exception, Event event, EventListener<?> listener) {}

    static class ContextLogger implements ExceptionLogger {
        final List<Logged> logged = new CopyOnWriteArrayList<>();

        @Override
        public void log(@NotNull Throwable e) {
            throw new AssertionError("the bus must call the method with context");
        }

        @Override
        public void log(@NotNull Throwable e, @NotNull Event event, @Nullable EventListener<?> listener) {
            logged.add(new Logged(e, event, listener));
        }
    }

    final ContextLogger logger = new ContextLogger();

    @AfterAll
    static void shutdown() {
        executor.shutdown();
    }

    static <T> T await(CompletableFuture<T> future) throws Exception {
        return future.get(5, TimeUnit.SECONDS);
    }

    @Test
    void sequentialTimeoutContinuesOnBusExecutor() throws Exception {
        EventBus bus = EventBus.createAsyncEventBus(executor, logger, TIMEOUT);
        AtomicReference<Continuation> stuck = new AtomicReference<>();
        AtomicReference<String> thread = new AtomicReference<>();
        EventListener<TestEvent> stuckListener =
                EventListener.of(ID, EventListener.Priority.FIRST, (TestEvent e, Continuation c) -> stuck.set(c));
        bus.registerListener(TestEvent.class, stuckListener);
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> {
            e.called.incrementAndGet();
            thread.set(Thread.currentThread().getName());
        });

        TestEvent event = await(bus.fire(new TestEvent()));

        Assertions.assertEquals(1, event.called.get());
        Assertions.assertEquals("bus", thread.get());
        Assertions.assertEquals(1, logger.logged.size());
        Logged timeout = logger.logged.getFirst();
        Assertions.assertInstanceOf(TimeoutException.class, timeout.exception());
        Assertions.assertSame(event, timeout.event());
        Assertions.assertSame(stuckListener, timeout.listener());

        // a late resume is logged and must not call the next listener again
        stuck.get().resume();
        Assertions.assertEquals(2, logger.logged.size());
        Assertions.assertTrue(logger.logged.getLast().exception().getMessage().contains("after it timed out"));
        Assertions.assertEquals(1, event.called.get());
    }

    @Test
    void syncBusTimeout() throws Exception {
        EventBus bus = EventBus.createSyncEventBus(logger, TIMEOUT);
        bus.registerListener(ID, TestEvent.class, EventListener.Priority.FIRST, (_, _) -> {});
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        Assertions.assertEquals(1, await(bus.fire(new TestEvent())).called.get());
        Assertions.assertEquals(1, logger.logged.size());
    }

    @Test
    void parallelTimeout() throws Exception {
        EventBus bus = EventBus.createAsyncEventBus(executor, logger, TIMEOUT);
        AtomicReference<Continuation> stuck = new AtomicReference<>();
        bus.registerListener(ID, TestEvent.class, (TestEvent e, Continuation c) -> stuck.set(c));
        bus.registerListener(ID, TestEvent.class, (TestEvent e) -> e.called.incrementAndGet());

        TestEvent event = await(bus.fireParallel(new TestEvent()));

        Assertions.assertEquals(1, event.called.get());
        Assertions.assertEquals(1, logger.logged.size());
        Assertions.assertInstanceOf(
                TimeoutException.class, logger.logged.getFirst().exception());
        Assertions.assertSame(event, logger.logged.getFirst().event());

        stuck.get().resumeWithException(new IllegalStateException("late"));
        Assertions.assertEquals(2, logger.logged.size());
        Assertions.assertEquals(
                "late", logger.logged.getLast().exception().getCause().getMessage());
    }

    @Test
    void resumingInTimeDoesNotTimeOut() throws Exception {
        Duration timeout = Duration.ofMillis(500); // generous, so that slow machines resume in time
        EventBus bus = EventBus.createAsyncEventBus(executor, logger, timeout);
        bus.registerListener(
                ID,
                TestEvent.class,
                (TestEvent _, Continuation c) -> CompletableFuture.delayedExecutor(10, TimeUnit.MILLISECONDS)
                        .execute(c::resume));

        await(bus.fire(new TestEvent()));
        await(bus.fireParallel(new TestEvent()));
        Thread.sleep(timeout.plusMillis(100));

        Assertions.assertEquals(List.of(), logger.logged);
    }

    @Test
    void loggerReceivesContext() throws Exception {
        EventBus bus = EventBus.createSyncEventBus(logger);
        EventListener<TestEvent> failing = EventListener.of(ID, (TestEvent _) -> {
            throw new IllegalStateException("boom");
        });
        bus.registerListener(TestEvent.class, failing);

        TestEvent sequential = await(bus.fire(new TestEvent()));
        TestEvent parallel = await(bus.fireParallel(new TestEvent()));

        Assertions.assertEquals(
                List.of(sequential, parallel),
                logger.logged.stream().map(Logged::event).toList());
        Assertions.assertTrue(logger.logged.stream().allMatch(l -> l.listener() == failing));
    }

    @Test
    void rejectedFireHasNoListener() {
        EventBus bus = EventBus.createAsyncEventBus(
                _ -> {
                    throw new RejectedExecutionException("rejected");
                },
                logger);
        bus.registerListener(ID, TestEvent.class, (TestEvent _) -> {});

        TestEvent event = new TestEvent();
        bus.fireAndForget(event);

        Assertions.assertEquals(1, logger.logged.size());
        Assertions.assertSame(event, logger.logged.getFirst().event());
        Assertions.assertNull(logger.logged.getFirst().listener());
    }

    @Test
    void timeoutValidation() throws Exception {
        Assertions.assertThrows(
                IllegalArgumentException.class, () -> EventBus.createSyncEventBus(logger, Duration.ZERO));
        Assertions.assertThrows(
                IllegalArgumentException.class, () -> EventBus.createSyncEventBus(logger, Duration.ofSeconds(-1)));

        // must neither overflow nor expire immediately
        EventBus bus = EventBus.createSyncEventBus(logger, Duration.ofSeconds(Long.MAX_VALUE));
        AtomicReference<Continuation> suspended = new AtomicReference<>();
        bus.registerListener(ID, TestEvent.class, (TestEvent _, Continuation c) -> suspended.set(c));
        CompletableFuture<TestEvent> future = bus.fire(new TestEvent());
        Thread.sleep(50);
        Assertions.assertFalse(future.isDone());
        suspended.get().resume();
        await(future);
        Assertions.assertEquals(List.of(), logger.logged);
    }
}
