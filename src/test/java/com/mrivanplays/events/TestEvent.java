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

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class TestEvent implements Event {
    final AtomicInteger called = new AtomicInteger(0);
    final AtomicBoolean parallel = new AtomicBoolean(false);
}
