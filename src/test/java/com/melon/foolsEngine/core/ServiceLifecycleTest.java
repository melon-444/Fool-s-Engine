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

import com.melon.foolsEngine.core.annotation.SubscribeEvent;
import com.melon.foolsEngine.core.events.Event;
import com.melon.foolsEngine.core.events.EventBus;
import com.melon.foolsEngine.core.events.builtInEvents.ServiceRegisteredEvent;
import com.melon.foolsEngine.core.events.builtInEvents.ServiceUnregisteredEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class ServiceLifecycleTest {
    private record Service(String name) {}

    public static final class ServiceListener {
        private final FoolsEngine engine;
        private final List<Event> events = new ArrayList<>();

        private ServiceListener(FoolsEngine engine) {
            this.engine = engine;
        }

        @SubscribeEvent
        public void onRegistered(ServiceRegisteredEvent event) {
            if (event.engine == engine && event.serviceType == Service.class) events.add(event);
        }

        @SubscribeEvent
        public void onUnregistered(ServiceUnregisteredEvent event) {
            if (event.engine == engine && event.serviceType == Service.class) events.add(event);
        }
    }

    @Test
    void publishesOrderedServiceChangesAndPreservesAnEqualReplacement() {
        EventBus bus = EventBus.get("SystemBus");
        if (bus == null) bus = EventBus.create("SystemBus");
        FoolsEngine engine = new FoolsEngine(8, 32, 1, 1, true, null);
        ServiceListener listener = new ServiceListener(engine);
        EventBus.addListener(listener);
        try {
            Service first = new Service("equal");
            Service replacement = new Service("equal");
            assertSame(first, engine.registerService(Service.class, first));
            engine.registerService(Service.class, first);
            engine.registerService(Service.class, replacement);
            assertFalse(engine.unregisterService(Service.class, first));
            assertSame(replacement, engine.getService(Service.class));
            assertSame(replacement, engine.unregisterService(Service.class));
            assertNull(engine.unregisterService(Service.class));
            assertNull(engine.getService(Service.class));
            assertEquals(0, listener.events.size());

            bus.process();
            assertEquals(4, listener.events.size());
            ServiceRegisteredEvent added = assertInstanceOf(ServiceRegisteredEvent.class, listener.events.get(0));
            assertSame(Service.class, added.serviceType);
            assertSame(first, added.service);
            assertSame(first, assertInstanceOf(ServiceUnregisteredEvent.class, listener.events.get(1)).service);
            assertSame(replacement, assertInstanceOf(ServiceRegisteredEvent.class, listener.events.get(2)).service);
            ServiceUnregisteredEvent removed =
                    assertInstanceOf(ServiceUnregisteredEvent.class, listener.events.get(3));
            assertSame(Service.class, removed.serviceType);
            assertSame(replacement, removed.service);
        } finally {
            bus.removeListener(listener);
            engine.systemScheduler.shutdown();
            bus.removeListener(engine.systemScheduler);
        }
    }
}
