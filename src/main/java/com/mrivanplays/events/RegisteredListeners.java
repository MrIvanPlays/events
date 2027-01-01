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
import java.util.function.Predicate;
import org.jetbrains.annotations.ApiStatus;

/**
 * The listeners of a single event class, in call order: higher priorities first, listeners with the
 * same priority in order of registration.
 *
 * <p>Events are fired far more often than listeners change, so the immutable snapshot used for
 * firing is cached. It is created by the first fire after a change rather than by the change
 * itself, so that registering many listeners does not copy the list every time.
 */
@ApiStatus.Internal
@SuppressWarnings("rawtypes") // it's fine
final class RegisteredListeners {

    private final List<RegisteredEventListener> sorted = new ArrayList<>();
    private volatile List<RegisteredEventListener> snapshot; // null if outdated

    synchronized void add(RegisteredEventListener listener) {
        int index = sorted.size();
        while (index > 0 && sorted.get(index - 1).priority() < listener.priority()) {
            index--;
        }
        sorted.add(index, listener);
        snapshot = null;
    }

    /**
     * Removes all listeners matching the filter.
     *
     * @param filter filter
     * @return true if there are no listeners left
     */
    synchronized boolean removeIf(Predicate<RegisteredEventListener> filter) {
        if (sorted.removeIf(filter)) {
            snapshot = null;
        }
        return sorted.isEmpty();
    }

    List<RegisteredEventListener> snapshot() {
        List<RegisteredEventListener> current = snapshot;
        return current != null ? current : createSnapshot();
    }

    private synchronized List<RegisteredEventListener> createSnapshot() {
        if (snapshot == null) {
            snapshot = List.copyOf(sorted);
        }
        return snapshot;
    }
}
