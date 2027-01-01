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

import java.util.Objects;
import org.jetbrains.annotations.NotNull;

public class TestResultedEvent implements ResultedEvent<ResultedEvent.GenericResult> {

    private GenericResult result = GenericResult.ALLOWED;

    @Override
    public @NotNull GenericResult result() {
        return result;
    }

    @Override
    public void setResult(@NotNull ResultedEvent.GenericResult newResult) {
        this.result = Objects.requireNonNull(newResult, "result");
    }
}
