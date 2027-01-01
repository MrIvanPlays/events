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

/** Represents an identifier of a listener. */
public interface ListenerIdentifier {

    /**
     * Compare to another identifier and return whether they are the same
     *
     * @param other identifier to compare to
     * @return true if matches, false otherwise
     */
    boolean matches(ListenerIdentifier other);
}
