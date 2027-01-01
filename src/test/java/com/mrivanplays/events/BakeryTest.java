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

import com.mrivanplays.events.reflection.Subscribe;
import com.mrivanplays.events.reflection.SubscribedEventListenerBakery;
import com.mrivanplays.events.reflection.SubscriptionEventListener;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class BakeryTest {

    abstract static class Identified implements SubscriptionEventListener {
        @Override
        public boolean matches(ListenerIdentifier other) {
            return other == this;
        }
    }

    // --- parameter validation ---

    static class StringParam extends Identified {
        @Subscribe
        public void on(String s) {}
    }

    static class NoParams extends Identified {
        @Subscribe
        public void on() {}
    }

    static class WrongSecondParam extends Identified {
        @Subscribe
        public void on(TestEvent e, String s) {}
    }

    static class StaticMethod extends Identified {
        @Subscribe
        public static void on(TestEvent e) {}
    }

    @Test
    void invalidMethodsRejected() {
        for (SubscriptionEventListener listener :
                List.of(new StringParam(), new NoParams(), new WrongSecondParam(), new StaticMethod())) {
            Assertions.assertThrows(
                    IllegalArgumentException.class,
                    () -> SubscribedEventListenerBakery.bakeListeners(listener),
                    listener.getClass().getSimpleName());
        }
    }

    public static class BaseEvent implements Event {
        final List<String> calls = new ArrayList<>();
    }

    public static class SubEvent extends BaseEvent {}

    public interface MarkerEvent extends Event {}

    static class SubEventListener extends Identified {
        @Subscribe
        public void on(SubEvent e) {
            e.calls.add("sub");
        }

        @Subscribe
        public void marker(MarkerEvent e) {}
    }

    @Test
    void eventSubclassAndInterfaceAccepted() {
        var baked = SubscribedEventListenerBakery.bakeListeners(new SubEventListener());
        Assertions.assertEquals(2, baked.size());
        Assertions.assertTrue(baked.containsKey(SubEvent.class));
        Assertions.assertTrue(baked.containsKey(MarkerEvent.class));

        EventBus bus = EventBus.createSyncEventBus(new CatchExceptionLogger());
        SubscribedEventListenerBakery.registerListeners(bus, new SubEventListener());
        Assertions.assertEquals(List.of("sub"), bus.fire(new SubEvent()).join().calls);
    }

    // --- inheritance ---

    static class BaseListener extends Identified {
        @Subscribe
        public void inherited(BaseEvent e) {
            e.calls.add("base-inherited");
        }

        @Subscribe
        public void overridden(BaseEvent e) {
            e.calls.add("base-overridden");
        }

        @Subscribe
        public void overriddenWithoutAnnotation(BaseEvent e) {
            e.calls.add("base-unannotated");
        }

        @Subscribe
        private void privateSameName(BaseEvent e) {
            e.calls.add("base-private");
        }
    }

    static class SubListener extends BaseListener {
        @Override
        @Subscribe
        public void overridden(BaseEvent e) {
            e.calls.add("sub-overridden");
        }

        @Override
        public void overriddenWithoutAnnotation(BaseEvent e) {
            e.calls.add("sub-unannotated");
        }

        @Subscribe
        private void privateSameName(BaseEvent e) {
            e.calls.add("sub-private");
        }
    }

    @Test
    void inheritance() {
        EventBus bus = EventBus.createSyncEventBus(new CatchExceptionLogger());
        SubscribedEventListenerBakery.registerListeners(bus, new SubListener());

        List<String> calls = new ArrayList<>(bus.fire(new BaseEvent()).join().calls);
        calls.sort(null);

        Assertions.assertEquals(List.of("base-inherited", "base-private", "sub-overridden", "sub-private"), calls);
    }

    abstract static class GenericListener<E extends Event> extends Identified {
        @Subscribe
        public abstract void on(E event);
    }

    static class ConcreteGenericListener extends GenericListener<TestEvent> {
        @Override
        @Subscribe
        public void on(TestEvent event) {
            event.called.incrementAndGet();
        }
    }

    @Test
    void genericBridgeMethodsNotRegistered() {
        var baked = SubscribedEventListenerBakery.bakeListeners(new ConcreteGenericListener());
        Assertions.assertEquals(1, baked.size());
        Assertions.assertEquals(1, baked.get(TestEvent.class).size());

        EventBus bus = EventBus.createSyncEventBus(new CatchExceptionLogger());
        SubscribedEventListenerBakery.registerListeners(bus, new ConcreteGenericListener());
        Assertions.assertEquals(1, bus.fire(new TestEvent()).join().called.get());
    }

    // --- exceptions thrown by subscribed methods ---

    static class ThrowingListener extends Identified {
        @Subscribe(priority = EventListener.Priority.FIRST)
        public void plain(TestEvent e) {
            throw new IllegalStateException("plain");
        }

        @Subscribe
        public void beforeResume(TestEvent e, Continuation c) {
            throw new IllegalStateException("beforeResume");
        }

        @Subscribe
        public void afterResume(TestEvent e, Continuation c) {
            c.resume();
            throw new IllegalStateException("afterResume");
        }

        @Subscribe(priority = EventListener.Priority.LAST)
        public void last(TestEvent e) {
            e.called.incrementAndGet();
        }
    }

    @Test
    void throwingSubscribedMethods() {
        CatchExceptionLogger logger = new CatchExceptionLogger();
        EventBus bus = EventBus.createSyncEventBus(logger);
        SubscribedEventListenerBakery.registerListeners(bus, new ThrowingListener());

        TestEvent event = bus.fire(new TestEvent()).join();

        Assertions.assertEquals(1, event.called.get());
        Assertions.assertEquals(3, logger.caught.size());
        for (Throwable logged : logger.caught) {
            // the original exception is the direct cause, not wrapped in reflection exceptions
            Assertions.assertInstanceOf(IllegalStateException.class, logged.getCause());
        }
        Assertions.assertEquals(0, logger.count(IllegalStateException.class)); // no double resumes
    }
}
