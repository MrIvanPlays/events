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

package com.mrivanplays.events.reflection;

import com.mrivanplays.events.Continuation;
import com.mrivanplays.events.Event;
import com.mrivanplays.events.EventBus;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Represents a utility class, which is to be used to bake and register event listeners, annotated
 * with {@link Subscribe} annotation.
 *
 * <p>Annotated methods are searched in the listener's class and all of its superclasses. An
 * annotated method that is overridden in a subclass is only registered once (calling the
 * override), and only if the override is annotated as well.
 *
 * <p>Annotated methods must not be static, must take either {@code (SomeEvent)} or {@code
 * (SomeEvent, Continuation)} as parameters, and must be accessible via reflection: when using the
 * Java module system, the listener's package must be opened to this library.
 */
@SuppressWarnings("unchecked") // it's checked bruh
public class SubscribedEventListenerBakery {

    /**
     * Bakes all methods of the specified subscribed event listener into individual event listeners.
     *
     * @param listener subscription event listener
     * @return baked map
     * @throws IllegalArgumentException if a method annotated with {@link Subscribe} is invalid
     */
    @NotNull
    public static Map<Class<? extends Event>, List<SubscribedEventListener>> bakeListeners(
            @NotNull SubscriptionEventListener listener) {
        Objects.requireNonNull(listener, "listener");
        Map<Class<? extends Event>, List<SubscribedEventListener>> ret = new HashMap<>();
        List<Method> subclassMethods = new ArrayList<>();
        for (Class<?> type = listener.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            List<Method> declared = new ArrayList<>();
            for (Method m : type.getDeclaredMethods()) {
                // bridge methods take part in overriding (e.g. of generic superclass methods), but are
                // never registered themselves, as they only delegate to the actual method
                declared.add(m);
                if (m.isBridge() || m.isSynthetic()) {
                    continue;
                }
                if (!m.isAnnotationPresent(Subscribe.class) || isOverridden(m, subclassMethods)) {
                    continue;
                }
                Class<? extends Event> eventClass = validate(m);
                boolean withContinuation = m.getParameterCount() == 2;
                if (!m.trySetAccessible()) {
                    throw new IllegalArgumentException("@Subscribe method "
                            + m
                            + " is not accessible. If using the Java module system, open its package to"
                            + " the events library.");
                }
                Subscribe anno = m.getAnnotation(Subscribe.class);
                ret.computeIfAbsent(eventClass, _ -> new ArrayList<>())
                        .add(new SubscribedEventListener(listener, anno.priority(), m, withContinuation));
            }
            subclassMethods.addAll(declared);
        }
        return ret;
    }

    private static Class<? extends Event> validate(Method m) {
        if (Modifier.isStatic(m.getModifiers())) {
            throw new IllegalArgumentException("@Subscribe method " + m + " must not be static");
        }
        Class<?>[] params = m.getParameterTypes();
        if (params.length != 1 && params.length != 2) {
            throw new IllegalArgumentException("@Subscribe method "
                    + m
                    + " has "
                    + params.length
                    + " parameters. Acceptable: (Event) or (Event, Continuation)");
        }
        if (!Event.class.isAssignableFrom(params[0])) {
            throw new IllegalArgumentException("@Subscribe method " + m + " must take an Event as its 1st parameter");
        }
        if (params.length == 2 && params[1] != Continuation.class) {
            throw new IllegalArgumentException(
                    "@Subscribe method " + m + " must take a Continuation as its 2nd parameter");
        }
        return (Class<? extends Event>) params[0];
    }

    /**
     * Returns whether the specified superclass method is overridden by any of the specified methods,
     * all of which are declared in subclasses of the superclass method's declaring class.
     */
    private static boolean isOverridden(Method superMethod, List<Method> subclassMethods) {
        int modifiers = superMethod.getModifiers();
        if (Modifier.isPrivate(modifiers) || Modifier.isStatic(modifiers)) {
            return false;
        }
        boolean packagePrivate = !Modifier.isPublic(modifiers) && !Modifier.isProtected(modifiers);
        for (Method m : subclassMethods) {
            if (Modifier.isStatic(m.getModifiers())
                    || !m.getName().equals(superMethod.getName())
                    || !Arrays.equals(m.getParameterTypes(), superMethod.getParameterTypes())) {
                continue;
            }
            if (packagePrivate
                    && !m.getDeclaringClass()
                            .getPackageName()
                            .equals(superMethod.getDeclaringClass().getPackageName())) {
                continue; // package-private methods cannot be overridden from another package
            }
            return true;
        }
        return false;
    }

    /**
     * Register all event listeners for the passed subscription event listener.
     *
     * @param bus bus to register to
     * @param listener listener
     * @throws IllegalArgumentException if a method annotated with {@link Subscribe} is invalid. No
     *     listeners are registered in this case.
     */
    public static void registerListeners(@NotNull EventBus bus, @NotNull SubscriptionEventListener listener) {
        Objects.requireNonNull(bus, "bus");
        Objects.requireNonNull(listener, "listener");
        for (Map.Entry<Class<? extends Event>, List<SubscribedEventListener>> entry :
                bakeListeners(listener).entrySet()) {
            for (SubscribedEventListener sub : entry.getValue()) {
                bus.registerListener(entry.getKey(), sub);
            }
        }
    }

    private SubscribedEventListenerBakery() {
        throw new IllegalArgumentException("Cannot create instance for utility class");
    }
}
