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

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Represents a bus of event listeners.
 *
 * <p>Listeners are matched by the exact class of the fired event: a listener registered for a
 * superclass or an interface of the fired event's class is <b>not</b> called.
 *
 * <p>Exceptions thrown by listeners, as well as exceptions passed to {@link
 * Continuation#resumeWithException(Throwable)}, are logged to the bus's {@link ExceptionLogger} and
 * never stop the event fire. A {@link Continuation} shall be resumed exactly once; additional
 * resumes are ignored and logged.
 */
@SuppressWarnings({"rawtypes", "unchecked"}) // its fine
public class EventBus {

    /**
     * Create a new asynchronous event bus.
     *
     * @param async executor to call event listeners on
     * @param logger exception logger
     * @return new event bus instance
     */
    public static EventBus createAsyncEventBus(@NotNull Executor async, @NotNull ExceptionLogger logger) {
        return new EventBus(async, logger);
    }

    /**
     * Creates a new synchronous event bus. Listeners are called on the thread firing the event, even
     * when fired via {@link #fireParallel(Event)}.
     *
     * @param logger exception logger
     * @return new event bus instance
     */
    public static EventBus createSyncEventBus(@NotNull ExceptionLogger logger) {
        return new EventBus(Runnable::run, logger);
    }

    private final Lock listenersLock = new ReentrantLock();
    private final AtomicLong registrationSequence = new AtomicLong();
    private final Map<Class<? extends Event>, SortedSet<RegisteredEventListener>> listeners = new ConcurrentHashMap<>();
    private final Executor async;
    private final ExceptionLogger logger;

    protected EventBus(@NotNull Executor async, @NotNull ExceptionLogger logger) {
        this.async = Objects.requireNonNull(async, "async");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    /**
     * Register a new listener
     *
     * @param identifier identifier
     * @param eventClass event class
     * @param onEventFired listener handle
     * @param <T> event type
     */
    public <T extends Event> void registerListener(
            @NotNull ListenerIdentifier identifier,
            @NotNull Class<T> eventClass,
            @NotNull BiConsumer<T, Continuation> onEventFired) {
        this.registerListener(identifier, eventClass, null, onEventFired);
    }

    /**
     * Register a new listener
     *
     * @param identifier identifier
     * @param eventClass event class
     * @param onEventFired listener handle
     * @param <T> event type
     */
    public <T extends Event> void registerListener(
            @NotNull ListenerIdentifier identifier, @NotNull Class<T> eventClass, @NotNull Consumer<T> onEventFired) {
        this.registerListener(identifier, eventClass, null, onEventFired);
    }

    /**
     * Register a new listener
     *
     * @param identifier identifier
     * @param eventClass event class
     * @param priority priority to register to, if null {@link EventListener.Priority#NORMAL} will be
     *     used.
     * @param onEventFired listener handle
     * @param <T> event type
     */
    public <T extends Event> void registerListener(
            @NotNull ListenerIdentifier identifier,
            @NotNull Class<T> eventClass,
            @Nullable Short priority,
            @NotNull BiConsumer<T, Continuation> onEventFired) {
        this.registerListener(eventClass, EventListener.of(identifier, priority, onEventFired));
    }

    /**
     * Register a new listener
     *
     * @param identifier identifier
     * @param eventClass event class
     * @param priority priority to register to, if null {@link EventListener.Priority#NORMAL} will be
     *     used.
     * @param onEventFired listener handle
     * @param <T> event type
     */
    public <T extends Event> void registerListener(
            @NotNull ListenerIdentifier identifier,
            @NotNull Class<T> eventClass,
            @Nullable Short priority,
            @NotNull Consumer<T> onEventFired) {
        this.registerListener(eventClass, EventListener.of(identifier, priority, onEventFired));
    }

    /**
     * Register a new listener.
     *
     * @param eventClass event class
     * @param listener listener to register
     * @param <T> event type
     */
    public <T extends Event> void registerListener(@NotNull Class<T> eventClass, @NotNull EventListener<T> listener) {
        Objects.requireNonNull(eventClass, "eventClass");
        Objects.requireNonNull(listener, "listener");
        Objects.requireNonNull(listener.identifier(), "listener identifier");
        listenersLock.lock();
        try {
            SortedSet<RegisteredEventListener> eventListeners = this.listeners.computeIfAbsent(
                    eventClass,
                    _ -> new ConcurrentSkipListSet<>(Comparator.comparing(
                                    (RegisteredEventListener l) -> l.listener().priority())
                            .reversed()
                            .thenComparingLong(RegisteredEventListener::registrationSequence)));
            eventListeners.add(new RegisteredEventListener<>(listener, registrationSequence.incrementAndGet()));
        } finally {
            listenersLock.unlock();
        }
    }

    /**
     * Unregisters a listener for the specified {@code eventClass}, registered by the specified {@link
     * ListenerIdentifier identifier} registrator, if there is such
     *
     * @param identifier registrator identifier
     * @param eventClass event class
     * @param <T> event
     */
    public <T extends Event> void unregisterListener(
            @NotNull ListenerIdentifier identifier, @NotNull Class<T> eventClass) {
        this.unregisterListener(identifier, eventClass, null);
    }

    /**
     * Unregisters a listener for the specified {@code eventClass}, registered by the specified {@link
     * ListenerIdentifier identifier} registrator, with the specified priority, if there is such
     *
     * @param identifier registrator identifier
     * @param eventClass event class
     * @param priority priority at which the listener is registered
     * @param <T> event
     */
    public <T extends Event> void unregisterListener(
            @NotNull ListenerIdentifier identifier, @NotNull Class<T> eventClass, @Nullable Short priority) {
        Objects.requireNonNull(identifier, "identifier");
        Objects.requireNonNull(eventClass, "eventClass");
        listenersLock.lock();
        try {
            SortedSet<RegisteredEventListener> eventListeners = this.listeners.get(eventClass);
            if (eventListeners == null) {
                return;
            }
            eventListeners.removeIf(listener -> {
                boolean identifierMatches = listener.listener().identifier().matches(identifier);
                if (identifierMatches && priority != null) {
                    return listener.listener().priority() == priority;
                }
                return identifierMatches;
            });
            if (eventListeners.isEmpty()) {
                this.listeners.remove(eventClass, eventListeners);
            }
        } finally {
            listenersLock.unlock();
        }
    }

    /**
     * Unregisters all listeners, registered by the specified {@link ListenerIdentifier identifier}
     *
     * @param identifier identifier registrator
     */
    public void unregisterListeners(@NotNull ListenerIdentifier identifier) {
        Objects.requireNonNull(identifier, "identifier");
        listenersLock.lock();
        try {
            for (Set<RegisteredEventListener> eventListeners : this.listeners.values()) {
                eventListeners.removeIf(
                        listener -> listener.listener().identifier().matches(identifier));
            }
            this.listeners.values().removeIf(Set::isEmpty);
        } finally {
            listenersLock.unlock();
        }
    }

    /**
     * Calls all the listeners for the inputted {@code event} and does not handle any event result.
     * If the bus's executor rejects the event fire, the rejection is logged.
     *
     * @param event event to call
     * @param <T> event
     */
    public <T extends Event> void fireAndForget(@NotNull T event) {
        this.fire(event).whenComplete((_, e) -> {
            if (e != null) {
                RegisteredEventListener.log(logger, e);
            }
        });
    }

    /**
     * Calls all the listeners for the inputted {@code event}, one after another, in priority order.
     *
     * @param event event to call
     * @return future, completed with the event, after all listeners have been called. Completed
     *     exceptionally only if the bus's executor rejects the event fire.
     * @param <T> event
     */
    @NotNull
    public <T extends Event> CompletableFuture<T> fire(@NotNull T event) {
        Objects.requireNonNull(event, "event");
        List<RegisteredEventListener> eventListeners = this.snapshotListeners(event);
        if (eventListeners.isEmpty()) {
            return CompletableFuture.completedFuture(event);
        }
        CompletableFuture<T> ret = new CompletableFuture<>();
        try {
            async.execute(new SequentialEventFire<>(ret, event, logger, eventListeners));
        } catch (Throwable e) {
            ret.completeExceptionally(e);
        }
        return ret;
    }

    /**
     * Calls all the listeners for the inputted {@code event} in parallel and waits for all of them to
     * finish before completing the returned future. Each listener is submitted to the bus's executor
     * separately, so listeners only actually run in parallel on an asynchronous event bus.
     *
     * <p>If the bus's executor rejects a listener, the rejection is logged and the listener is
     * treated as finished.
     *
     * @param event event to call
     * @return future, completed with the event, after all listeners have been called.
     * @param <T> event
     */
    @NotNull
    public <T extends Event> CompletableFuture<T> fireParallel(@NotNull T event) {
        Objects.requireNonNull(event, "event");
        List<RegisteredEventListener> eventListeners = this.snapshotListeners(event);
        if (eventListeners.isEmpty()) {
            return CompletableFuture.completedFuture(event);
        }
        CompletableFuture<T> ret = new CompletableFuture<>();
        AtomicInteger remaining = new AtomicInteger(eventListeners.size());
        this.dispatchParallel(event, eventListeners, () -> {
            if (remaining.decrementAndGet() == 0) {
                ret.complete(event);
            }
        });
        return ret;
    }

    /**
     * Calls all the listeners for the inputted {@code event} in parallel and does not wait for the
     * outcome.
     *
     * @param event event to call
     * @param <T> event
     */
    public <T extends Event> void fireParallelAndForget(@NotNull T event) {
        Objects.requireNonNull(event, "event");
        this.dispatchParallel(event, this.snapshotListeners(event), () -> {});
    }

    private <T extends Event> void dispatchParallel(
            T event, List<RegisteredEventListener> eventListeners, Runnable onListenerDone) {
        for (RegisteredEventListener listener : eventListeners) {
            ParallelContinuationImpl continuation = new ParallelContinuationImpl(listener, logger, onListenerDone);
            try {
                async.execute(() -> {
                    try {
                        listener.listener().onEventFired(event, continuation);
                    } catch (Throwable e) {
                        continuation.threw(e);
                    }
                });
            } catch (Throwable e) {
                continuation.threw(e); // executor rejected the task
            }
        }
    }

    private List<RegisteredEventListener> snapshotListeners(Event event) {
        SortedSet<RegisteredEventListener> eventListeners = this.listeners.get(event.getClass());
        return eventListeners == null ? List.of() : List.copyOf(eventListeners);
    }
}
