// foolsEngine - A custom 3D game engine in Java
// Copyright (C) 2026  melon_444
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see <https://www.gnu.org/licenses/>.
package com.melon.foolsEngine.core.events;

import com.melon.foolsEngine.core.annotation.InstanceBusSubscriber;
import com.melon.foolsEngine.core.annotation.SubscribeEvent;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Event bus with queued and immediate dispatch. A listener receives events of
 * its subscribed type and any subtype.
 * <p>
 * Each bus has a unique {@link #busId()}, stored in a static registry keyed by id.
 * Bus instances are created by {@link #create(String)} (or via the {@code @EventBus}
 * annotation at class-load time).
 * <p>
 * Events queued via {@link #emit(Event)} are dispatched in batches by
 * {@link #process()}. Register listeners directly with {@link #subscribe} or
 * bind annotated methods with the registration methods below.
 */
public class EventBus {

    private static final Map<String, EventBus> BUSES = new ConcurrentHashMap<>();

    /** Returns the bus registered under {@code id}, or null. */
    public static EventBus get(String id) {
        return BUSES.get(id);
    }

    /**
     * Creates and registers a new bus under {@code id}.
     * @throws IllegalStateException if a bus with this id already exists.
     */
    public static EventBus create(String id) {
        Objects.requireNonNull(id, "id");

        EventBus bus = new EventBus(id);
        EventBus existing = BUSES.putIfAbsent(id, bus);

        if (existing != null) {
            throw new IllegalStateException(
                    "Duplicate EventBus id: " + id
            );
        }
        return bus;
    }

    private final String busId;
    // Mutations are synchronized on this. Dispatch sees a complete immutable snapshot.
    private volatile Map<Class<? extends Event>, List<Handler>> listeners = Map.of();
    private final Map<Object, List<Handler>> registeredInstances = new IdentityHashMap<>();
    private final Set<Class<?>> registeredStaticClasses = new HashSet<>();

    private final Queue<Event> pending = new ArrayDeque<>();
    private final Object queueLock = new Object();
    private final Object processLock = new Object();
    private boolean processing;

    EventBus(String busId) {
        this.busId = busId;
    }

    public String busId() { return busId; }

    /** A listener registration that can be closed repeatedly. */
    @FunctionalInterface
    public interface Subscription extends AutoCloseable {
        @Override
        void close();
    }

    /**
     * Subscribes to an event type on this bus. Closing the returned subscription
     * stops further delivery. An invocation already in progress may finish.
     */
    public synchronized <E extends Event> Subscription subscribe(Class<E> eventType, Consumer<? super E> listener) {
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(listener, "listener");
        Handler handler = new Handler(eventType, event -> listener.accept(eventType.cast(event)));
        List<Handler> registration = List.of(handler);
        addHandlers(registration);
        return () -> removeHandlers(registration);
    }

    /**
     * Scans {@code clazz} for static {@code @SubscribeEvent} methods and registers them.
     * Called automatically for {@code @EventBusSubscriber} classes during class loading.
     */
    public synchronized void registerStaticSubscribers(Class<?> clazz) {
        Objects.requireNonNull(clazz, "clazz");
        if (registeredStaticClasses.contains(clazz)) return;
        List<Handler> handlers = Arrays.stream(clazz.getDeclaredMethods())
                .filter(method -> Modifier.isStatic(method.getModifiers()))
                .filter(method -> method.isAnnotationPresent(SubscribeEvent.class))
                .map(method -> handlerFor(method, null))
                .toList();
        addHandlers(handlers);
        registeredStaticClasses.add(clazz);
    }

    /**
     * Registers all instance {@code @SubscribeEvent} methods on
     * {@code subscriber} (includes inherited public @SubscribeEvent methods)
     * onto the bus specified by the class's {@code @InstanceBusSubscriber} annotation.
     * Un-annotated classes default to {@code SystemBus}.
     * Idempotent: calling with the same instance again is a no-op.
     */
    public static void addListener(Object subscriber) {
        InstanceBusSubscriber ibs = subscriber.getClass().getAnnotation(InstanceBusSubscriber.class);
        String busId = ibs != null ? ibs.id() : "SystemBus";
        EventBus bus = get(busId);
        if (bus == null)
            throw new IllegalStateException("Bus not found: " + busId);
        bus.registerListener(subscriber);
    }

    /** Registers a subscriber's public annotated instance methods on this bus. */
    public synchronized void registerListener(Object subscriber) {
        Objects.requireNonNull(subscriber, "subscriber");
        if (registeredInstances.containsKey(subscriber)) return;
        List<Handler> handlers = Arrays.stream(subscriber.getClass().getMethods())
                .filter(method -> !Modifier.isStatic(method.getModifiers()))
                .filter(method -> method.isAnnotationPresent(SubscribeEvent.class))
                .map(method -> handlerFor(method, subscriber))
                .toList();
        if (handlers.isEmpty()) return;
        addHandlers(handlers);
        registeredInstances.put(subscriber, handlers);
    }

    /** Removes an instance's annotated-method subscriptions from every named bus. */
    public static void removeListeners(Object subscriber) {
        Objects.requireNonNull(subscriber, "subscriber");
        for (EventBus bus : BUSES.values()) bus.removeListener(subscriber);
    }

    /**
     * Removes all annotated-method listeners belonging to {@code subscriber}.
     * An invocation already in progress may finish.
     */
    public synchronized void removeListener(Object subscriber) {
        Objects.requireNonNull(subscriber, "subscriber");
        List<Handler> handlers = registeredInstances.remove(subscriber);
        if (handlers != null) removeHandlers(handlers);
    }

    private void addHandlers(List<Handler> handlers) {
        if (handlers.isEmpty()) return;
        Map<Class<? extends Event>, List<Handler>> updated = new HashMap<>(listeners);
        for (Handler handler : handlers) {
            List<Handler> entries = new ArrayList<>(updated.getOrDefault(handler.eventType, List.of()));
            entries.add(handler);
            updated.put(handler.eventType, List.copyOf(entries));
        }
        listeners = Map.copyOf(updated);
    }

    private synchronized void removeHandlers(List<Handler> handlers) {
        if (handlers.stream().noneMatch(handler -> handler.active)) return;
        for (Handler handler : handlers) handler.active = false;
        Map<Class<? extends Event>, List<Handler>> updated = new HashMap<>(listeners);
        for (Handler handler : handlers) {
            List<Handler> current = updated.get(handler.eventType);
            if (current == null || !current.contains(handler)) continue;
            List<Handler> remaining = current.stream().filter(entry -> entry != handler).toList();
            if (remaining.isEmpty()) updated.remove(handler.eventType);
            else updated.put(handler.eventType, remaining);
        }
        listeners = Map.copyOf(updated);
    }

    private Handler handlerFor(Method m, Object target) {
        if (!Modifier.isPublic(m.getModifiers()))
            throw new IllegalArgumentException("@SubscribeEvent method must be public: " + m);
        if (m.getReturnType() != void.class)
            throw new IllegalArgumentException("@SubscribeEvent method must return void: " + m);
        Class<?>[] params = m.getParameterTypes();
        if (params.length != 1)
            throw new IllegalArgumentException("@SubscribeEvent method must have exactly 1 parameter: " + m);
        if (!Event.class.isAssignableFrom(params[0]))
            throw new IllegalArgumentException("@SubscribeEvent parameter must extend Event: " + m);
        if (!m.canAccess(target) && !m.trySetAccessible())
            throw new IllegalArgumentException("@SubscribeEvent method is inaccessible: " + m);
        return new Handler(params[0].asSubclass(Event.class), event -> {
            try {
                m.invoke(target, event);
            } catch (InvocationTargetException e) {
                throw new IllegalStateException("Event dispatch failed for " + m, e.getCause());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Event dispatch failed for " + m, e);
            }
        });
    }

    // ── Frame lifecycle ──

    /** Queues an event for dispatch in the next {@link #process()} call. */
    public void emit(Event event) {
        Objects.requireNonNull(event, "event");
        synchronized (queueLock) {
            pending.add(event);
        }
    }

    /** Dispatches this event on the calling thread. */
    public void emitNow(Event event) {
        dispatch(Objects.requireNonNull(event, "event"));
    }

    /**
     * Dispatches the events present at the start of this batch. Events emitted
     * during the batch wait for the next call. Recursive calls have no effect.
     * If a listener throws, the failed event is consumed and later events stay queued.
     */
    public void process() {
        synchronized (processLock) {
            if (processing) return;
            processing = true;
            try {
                int remaining;
                synchronized (queueLock) {
                    remaining = pending.size();
                }
                for (int i = 0; i < remaining; i++) {
                    Event event;
                    synchronized (queueLock) {
                        event = pending.remove();
                    }
                    dispatch(event);
                }
            } finally {
                processing = false;
            }
        }
    }

    /** Drains queued events in up to {@code maxRounds} batches. */
    public void flush(int maxRounds) {
        if (maxRounds < 0) throw new IllegalArgumentException("Negative flush rounds");
        synchronized (processLock) {
            if (processing) throw new IllegalStateException("Cannot flush an event bus from its own batch");
            for (int round = 0; round < maxRounds && hasPendingEvents(); round++) process();
            if (hasPendingEvents()) {
                throw new IllegalStateException("EventBus flush exceeded " + maxRounds
                        + " rounds; listeners may be emitting recursively");
            }
        }
    }

    private boolean hasPendingEvents() {
        synchronized (queueLock) {
            return !pending.isEmpty();
        }
    }
    
    private void dispatch(Event event) {
        Map<Class<? extends Event>, List<Handler>> snapshot = listeners;
        for (Class<?> type = event.getClass(); type != Object.class; type = type.getSuperclass()) {
            List<Handler> handlers = snapshot.get(type);
            if (handlers == null) continue;
            for (Handler handler : handlers) {
                if (handler.active) handler.callback.accept(event);
            }
        }
    }

    private static final class Handler {
        private final Class<? extends Event> eventType;
        private final Consumer<Event> callback;
        private volatile boolean active = true;

        private Handler(Class<? extends Event> eventType, Consumer<Event> callback) {
            this.eventType = eventType;
            this.callback = callback;
        }
    }
}
