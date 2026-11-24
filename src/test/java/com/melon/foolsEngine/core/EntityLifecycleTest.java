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

import com.melon.foolsEngine.core.ECS.basicComponents.Component;
import com.melon.foolsEngine.core.ECS.system.ServerSystem;
import com.melon.foolsEngine.core.events.EventBus;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EntityLifecycleTest {
    public static final class Marker extends Component {}

    public static final class MarkerSystem extends ServerSystem<Void> {
        public MarkerSystem(FoolsEngine engine) {
            super(engine, null);
            requiredComponents.add(Marker.class);
        }
    }

    public static final class AllEntities extends ServerSystem<Void> {
        public AllEntities(FoolsEngine engine) {
            super(engine, null);
        }
    }

    @Test
    void stableIdsSurviveDeletionAndComponentQueriesTrackMembership() {
        var bus = EventBus.get("SystemBus");
        if (bus == null) bus = EventBus.create("SystemBus");
        var engine = new FoolsEngine(8, 32, 1, 1, true, null);
        try {
            var entities = engine.entityManager;
            var systems = engine.systemManager;
            assertThrows(IllegalArgumentException.class, () -> entities.destroyEntity(0));
            engine.componentManager.registerComponent(Marker.class);
            int first = entities.createEntity();
            int middle = entities.createEntity();
            int last = entities.createEntity();
            var marker = new Marker();
            entities.bindComponent(last, marker);

            var markerSystem = systems.registerSystem(MarkerSystem.class);
            var allEntities = systems.registerSystem(AllEntities.class);
            assertEquals(Set.of(last), markerSystem.entities);
            assertEquals(Set.of(first, middle, last), allEntities.entities);
            assertThrows(IllegalStateException.class, () -> systems.registerSystem(MarkerSystem.class));
            assertSame(markerSystem, systems.getRegisteredSystems().get(MarkerSystem.class));
            assertThrows(IllegalArgumentException.class, () -> entities.bindComponent(last, new Marker()));
            var components = engine.componentManager.getComponentSparseSet(Marker.class);
            assertEquals(1, components.getSize());
            assertSame(marker, entities.getComponent(last, Marker.class));

            entities.destroyEntity(middle);
            assertEquals(Set.of(last), markerSystem.entities);
            assertEquals(Set.of(first, last), allEntities.entities);
            assertFalse(entities.isAlive(middle));
            assertSame(marker, entities.getComponent(last, Marker.class));
            assertEquals(1, components.getSize());
            assertThrows(IllegalArgumentException.class, () -> entities.destroyEntity(middle));
            assertThrows(IllegalArgumentException.class, () -> entities.destroyEntity(-1));
            assertEquals(java.util.List.of(last), entities.query(Marker.class));
            assertSame(marker, entities.removeComponent(last, Marker.class));
            assertTrue(markerSystem.entities.isEmpty());
            assertEquals(0, components.getSize());
            entities.destroyEntity(last);
            int[] batch = entities.createEntities(7);
            assertTrue(batch[0] > last);
            assertFalse(entities.isAlive(last));
            assertTrue(allEntities.entities.contains(batch[6]));
            assertThrows(IllegalStateException.class, () -> entities.createEntities(1));
            assertEquals(8, entities.query().size());
        } finally {
            bus.removeListener(engine.systemScheduler);
            engine.systemScheduler.shutdown();
        }
    }
}
