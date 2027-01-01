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

public class DummyIdentifier implements ListenerIdentifier {

    public static DummyIdentifier INSTANCE = new DummyIdentifier();

    private DummyIdentifier() {}

    @Override
    public boolean matches(ListenerIdentifier other) {
        return other instanceof DummyIdentifier;
    }
}
