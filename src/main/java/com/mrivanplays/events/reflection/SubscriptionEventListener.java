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

import com.mrivanplays.events.ListenerIdentifier;

/**
 * Classes which listen to multiple events via methods, annotated with {@link Subscribe}, must
 * implement this interface.
 */
public interface SubscriptionEventListener extends ListenerIdentifier {}
