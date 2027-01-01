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

public class PrioritizedTestEvent implements Event {
    List<Short> order = new ArrayList<>();
}
