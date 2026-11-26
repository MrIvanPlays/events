package com.mrivanplays.events;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jetbrains.annotations.NotNull;

/** Thread-safe exception logger capturing logged exceptions. */
public class CatchExceptionLogger implements ExceptionLogger {

  final List<Throwable> caught = new CopyOnWriteArrayList<>();

  @Override
  public void log(@NotNull Throwable e) {
    caught.add(e);
  }

  long count(Class<? extends Throwable> type) {
    return caught.stream().filter(type::isInstance).count();
  }
}
