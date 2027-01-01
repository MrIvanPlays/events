# events

An easy to use events API for Java applications, with support for listeners that perform
asynchronous work in the middle of an event fire.

Requires Java 25.

## Installation

<!-- x-release-please-released-start-version -->
```xml
<dependency>
  <groupId>com.mrivanplays</groupId>
  <artifactId>events</artifactId>
  <version>1.0.2</version>
</dependency>
```
<!-- x-release-please-released-end -->

## Usage

### Creating a bus

```java
// listeners are called on the thread that fires the event
EventBus bus = EventBus.createSyncEventBus(ExceptionLogger.from(logger));

// listeners are called on the given executor
EventBus bus = EventBus.createAsyncEventBus(executor, ExceptionLogger.from(logger));

// continue without listeners that do not resume their continuation within 10 seconds
EventBus bus = EventBus.createAsyncEventBus(executor, ExceptionLogger.from(logger), Duration.ofSeconds(10));
```

### Events and listeners

```java
public class UserJoinEvent implements Event {
  // ...
}

// simple listener
bus.registerListener(identifier, UserJoinEvent.class, event -> greet(event));

// listener with a priority (higher priorities are called first)
bus.registerListener(identifier, UserJoinEvent.class, EventListener.Priority.FIRST, event -> audit(event));

// listener doing asynchronous work: the next listener is only called after resume()
bus.registerListener(identifier, UserJoinEvent.class, (event, continuation) ->
    database.loadProfile(event.user()).whenComplete((profile, error) -> {
      if (error != null) {
        continuation.resumeWithException(error);
        return;
      }
      event.setProfile(profile);
      continuation.resume();
    }));
```

The `ListenerIdentifier` identifies who registered a listener, so all of its listeners can be
unregistered at once via `bus.unregisterListeners(identifier)`.

### Annotated listeners

```java
public class MyListener implements SubscriptionEventListener {

  @Subscribe
  public void onJoin(UserJoinEvent event) {
    // ...
  }

  @Subscribe(priority = EventListener.Priority.LAST)
  public void onJoinAsync(UserJoinEvent event, Continuation continuation) {
    // ...
    continuation.resume();
  }

  @Override
  public boolean matches(ListenerIdentifier other) {
    return other == this;
  }
}

SubscribedEventListenerBakery.registerListeners(bus, new MyListener());
```

Annotated methods in superclasses are registered as well. When using the Java module system, the
listener's package must be opened to this library:

```java
module my.app {
  requires com.mrivanplays.events;

  opens my.app.listeners to com.mrivanplays.events;
}
```

### Firing events

```java
// call listeners one after another, in priority order
bus.fire(event).thenAccept(e -> ...);

// call all listeners at once (in parallel on an async bus) and wait for all of them
bus.fireParallel(event).thenAccept(e -> ...);

// fire without waiting for the outcome
bus.fireAndForget(event);
bus.fireParallelAndForget(event);
```

## Things to know

- **Listeners are matched by the exact event class.** A listener for `BaseEvent` is not called when
  a subclass of `BaseEvent` is fired.
- **A `Continuation` must be resumed exactly once.** If it is never resumed, the event fire never
  completes, unless the bus has a continuation timeout. Additional resumes are ignored and logged.
- **The continuation timeout starts when the listener returns.** When it is exceeded, a
  `TimeoutException` is logged and the fire continues; a later resume is ignored and logged. A
  listener that blocks its thread is not interrupted.
- **Listeners run on the bus's executor.** On an async bus this also holds after a listener resumes
  from another thread. A sync bus has no threads of its own, so there the remaining listeners run on
  the thread that called `resume()`.
- **Exceptions never stop an event fire.** Exceptions thrown by listeners, and exceptions passed to
  `resumeWithException`, are logged to the bus's `ExceptionLogger` and the fire continues with the
  next listener. To find out which event and listener failed, override
  `ExceptionLogger#log(Throwable, Event, EventListener)`.

## Building

```shell
mvn verify
```

Releases are signed with GPG, which is enabled by the `release` profile:

```shell
mvn deploy -Prelease
```

## License

MIT
