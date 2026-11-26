/*
 * Copyright (c) Ivan Pekov 2026
 * Copyright (c) Contributors 2026
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

package com.mrivanplays.events;

import java.util.concurrent.atomic.AtomicBoolean;
import org.jetbrains.annotations.ApiStatus;

/**
 * Continuation handed to a single listener during a parallel event fire. Only the first resume
 * counts; further resumes are ignored (and logged).
 */
@ApiStatus.Internal
final class ParallelContinuationImpl implements Continuation {

  private final RegisteredEventListener<?> listener;
  private final ExceptionLogger logger;
  private final Runnable onDone;
  private final AtomicBoolean resumed = new AtomicBoolean();

  ParallelContinuationImpl(
      RegisteredEventListener<?> listener, ExceptionLogger logger, Runnable onDone) {
    this.listener = listener;
    this.logger = logger;
    this.onDone = onDone;
  }

  @Override
  public void resume() {
    this.complete(null);
  }

  @Override
  public void resumeWithException(Throwable e) {
    this.complete(
        e == null
            ? new NullPointerException("resumeWithException called with a null exception")
            : e);
  }

  @Override
  public boolean isParallel() {
    return true;
  }

  private void complete(Throwable failure) {
    if (!resumed.compareAndSet(false, true)) {
      RegisteredEventListener.log(logger, listener.resumedTwice(failure));
      return;
    }
    if (failure != null) {
      RegisteredEventListener.log(logger, listener.failure(failure));
    }
    onDone.run();
  }

  /**
   * Called when the listener threw an exception out of its handle, or could not be scheduled.
   * Counts as a resume with that exception, unless the listener has already resumed, in which case
   * the exception is only logged.
   */
  void threw(Throwable e) {
    boolean first = resumed.compareAndSet(false, true);
    RegisteredEventListener.log(logger, listener.failure(e));
    if (first) {
      onDone.run();
    }
  }
}
