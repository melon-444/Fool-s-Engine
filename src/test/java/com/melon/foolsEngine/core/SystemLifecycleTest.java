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
package com.melon.foolsEngine.core;

import com.melon.foolsEngine.api.util.AsyncScheduler;
import com.melon.foolsEngine.core.ECS.system.ServerSystem;
import com.melon.foolsEngine.core.annotation.InstanceBusSubscriber;
import com.melon.foolsEngine.core.annotation.SubscribeEvent;
import com.melon.foolsEngine.core.async.JavaAsyncScheduler;
import com.melon.foolsEngine.core.events.Event;
import com.melon.foolsEngine.core.events.EventBus;
import com.melon.foolsEngine.core.events.builtInEvents.SystemRegisteredEvent;
import com.melon.foolsEngine.core.events.builtInEvents.SystemUnregisteredEvent;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.*;

class SystemLifecycleTest {
    @Test
    void ownsTheDefaultAsyncServiceAndLeavesAReplacementToItsOwner() throws Exception {
        FoolsEngine engine = new FoolsEngine(8, 32, 1, 1, true, null);
        AsyncScheduler defaultScheduler = engine.getService(AsyncScheduler.class);
        try (JavaAsyncScheduler replacement = new JavaAsyncScheduler(1)) {
            assertNotNull(defaultScheduler);
            assertEquals(42, defaultScheduler.submit(() -> 42).await());
            engine.registerService(AsyncScheduler.class, replacement);
            AsyncProbeSystem system = engine.systemManager.registerSystem(AsyncProbeSystem.class);
            Thread.sleep(Duration.ofMillis(25));
            engine.systemScheduler.update();
            assertTrue(system.ranOnRegisteredWorker);

            engine.systemScheduler.shutdown();
            assertThrows(RejectedExecutionException.class, () -> defaultScheduler.submit(() -> 0));
            assertSame(replacement, engine.getService(AsyncScheduler.class));
            assertEquals(42, replacement.submit(() -> 42).await());
        } finally {
            engine.systemScheduler.shutdown();
        }
    }

    @Test
    void notifiesExactInstancesAndDetachesAnnotationListeners() {
        EventBus bus = systemBus();
        FoolsEngine engine = new FoolsEngine(8, 32, 1, 1, true, null);
        int entity = engine.entityManager.createEntity();
        List<Object> notifications = new ArrayList<>();
        try (EventBus.Subscription registered = bus.subscribe(SystemRegisteredEvent.class, event -> {
            if (event.systemManager == engine.systemManager) notifications.add(event.system);
        }); EventBus.Subscription unregistered = bus.subscribe(SystemUnregisteredEvent.class, event -> {
            if (event.systemManager == engine.systemManager) notifications.add(event.system);
        })) {
            ListeningSystem first = engine.systemManager.registerSystem(ListeningSystem.class);
            assertEquals(Set.of(entity), first.initialEntities);
            bus.emitNow(new ProbeEvent());
            assertEquals(1, first.probes);
            engine.systemManager.unregisterSystem(ListeningSystem.class);
            assertEquals(1, first.stops);
            assertNull(engine.getService(ListeningSystem.class));

            ListeningSystem second = engine.systemManager.registerSystem(ListeningSystem.class);
            bus.emitNow(new ProbeEvent());
            assertEquals(1, first.probes);
            assertEquals(1, second.probes);
            engine.systemScheduler.shutdown();
            engine.systemScheduler.shutdown();
            bus.emitNow(new ProbeEvent());
            bus.process();
            assertEquals(1, second.probes);
            assertEquals(1, second.stops);
            assertTrue(engine.systemManager.getRegisteredSystems().isEmpty());
            assertNull(engine.getService(AsyncScheduler.class));
            assertEquals(List.of(first, first, second, second), notifications);
            assertThrows(IllegalStateException.class, engine.systemScheduler::update);
        } finally {
            engine.systemScheduler.shutdown();
        }
    }

    @Test
    void failedStartupUnregistersOwnedServiceAndCanBeRetried() {
        systemBus();
        FoolsEngine engine = new FoolsEngine(8, 32, 1, 1, true, null);
        try {
            for (int attempt = 0; attempt < 2; attempt++) {
                IllegalStateException failure = assertThrows(IllegalStateException.class,
                        () -> engine.systemManager.registerSystem(FailingSystem.class));
                assertEquals("startup failed", failure.getMessage());
                assertNull(engine.getService(FailingSystem.class));
                assertFalse(engine.systemManager.getRegisteredSystems().containsKey(FailingSystem.class));
            }
        } finally {
            engine.systemScheduler.shutdown();
        }
    }

    private static EventBus systemBus() {
        EventBus bus = EventBus.get("SystemBus");
        return bus == null ? EventBus.create("SystemBus") : bus;
    }

    static final class ProbeEvent extends Event {}

    public static final class AsyncProbeSystem extends ServerSystem<Void> {
        boolean ranOnRegisteredWorker;

        public AsyncProbeSystem(FoolsEngine engine) {
            super(engine, null);
        }

        @Override
        public void update(float dt, Void context) {
            JavaAsyncScheduler scheduler = (JavaAsyncScheduler) getService(AsyncScheduler.class);
            ranOnRegisteredWorker = scheduler.isWorkerThread();
        }
    }

    @InstanceBusSubscriber
    public static final class ListeningSystem extends ServerSystem<Void> {
        Set<Integer> initialEntities;
        int probes;
        int stops;

        public ListeningSystem(FoolsEngine engine) {
            super(engine, null);
        }

        @Override public void onStart() {
            initialEntities = Set.copyOf(entities);
            registerService(ListeningSystem.class, this);
        }

        @Override public void onStop() {
            stops++;
            unregisterService(ListeningSystem.class, this);
        }

        @SubscribeEvent
        public void onProbe(ProbeEvent event) {
            probes++;
        }
    }

    public static final class FailingSystem extends ServerSystem<Void> {
        public FailingSystem(FoolsEngine engine) {
            super(engine, null);
        }

        @Override public void onStart() {
            registerService(FailingSystem.class, this);
            throw new IllegalStateException("startup failed");
        }

        @Override public void onStop() {
            unregisterService(FailingSystem.class, this);
        }
    }
}
