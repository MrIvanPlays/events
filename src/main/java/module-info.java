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

/** An easy to use events API, with support for listeners that perform asynchronous work. */
module com.mrivanplays.events {
    requires transitive java.logging;
    requires static org.jetbrains.annotations;

    exports com.mrivanplays.events;
    exports com.mrivanplays.events.reflection;
}
