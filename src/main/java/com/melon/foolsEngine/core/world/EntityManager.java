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
package com.melon.foolsEngine.core.world;

import com.melon.foolsEngine.core.ECS.basicComponents.Component;
import com.melon.foolsEngine.core.FoolsEngine;
import com.melon.foolsEngine.core.events.EventBus;
import com.melon.foolsEngine.core.events.builtInEvents.ComponentAddedEvent;
import com.melon.foolsEngine.core.events.builtInEvents.ComponentRemovedEvent;
import com.melon.foolsEngine.core.events.builtInEvents.EntityCreatedEvent;
import com.melon.foolsEngine.core.events.builtInEvents.EntityDestroyedEvent;
import com.melon.foolsEngine.api.util.Signature;
import com.melon.foolsEngine.api.util.SparseSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public class EntityManager {
    private final FoolsEngine engine;
    private final LinkedHashMap<Integer, Signature> signatures = new LinkedHashMap<>();
    private long nextId;

    public EntityManager(FoolsEngine engine) {
        this.engine = engine;
    }

    /** Signatures in creation order. Use query() for the corresponding stable IDs. */
    public synchronized Signature[] getEntitySignatures() {
        return signatures.values().stream().map(Signature::copy).toArray(Signature[]::new);
    }

    public synchronized boolean isAlive(int entity) {
        return signatures.containsKey(entity);
    }

    public synchronized int createEntity() {
        checkCapacity(1);
        return addEntity(EventBus.get("SystemBus"));
    }

    /** Creates empty entities as a batch. Capacity is checked before any entity is created. */
    public synchronized int[] createEntities(int count) {
        if (count < 0) throw new IllegalArgumentException("Negative entity count");
        checkCapacity(count);
        int[] ids = new int[count];
        EventBus bus = EventBus.get("SystemBus");
        for (int i = 0; i < count; i++) ids[i] = addEntity(bus);
        return ids;
    }

    private void checkCapacity(int count) {
        if (count > engine.MAX_ENTITIES - signatures.size()) {
            throw new IllegalStateException("Too many entities");
        }
        if (nextId + count > (long) Integer.MAX_VALUE + 1) {
            throw new IllegalStateException("Entity ID space exhausted");
        }
    }

    private int addEntity(EventBus bus) {
        int id = (int) nextId++;
        Signature signature = new Signature(engine.MAX_COMPONENTS);
        signatures.put(id, signature);
        engine.systemManager.entitySignatureChanged(id, signature);
        if (bus != null) bus.emit(new EntityCreatedEvent(id));
        return id;
    }

    public synchronized void destroyEntity(int entity) {
        requireAlive(entity);
        engine.componentManager.clearComponentFromSet(entity);
        engine.systemManager.removeEntity(entity);
        signatures.remove(entity);
        EventBus bus = EventBus.get("SystemBus");
        if (bus != null) bus.emit(new EntityDestroyedEvent(entity));
    }

    public synchronized Signature getSignature(int entity) {
        return requireAlive(entity).copy();
    }

    /** Returns a snapshot of live IDs that have every requested component type. */
    @SafeVarargs
    public final synchronized List<Integer> query(Class<? extends Component>... types) {
        Signature required = new Signature(engine.MAX_COMPONENTS);
        for (Class<? extends Component> type : types) {
            Signature signature = engine.componentManager.getComponentSignature(type);
            if (signature == null) return List.of();
            required.mix(signature);
        }
        ArrayList<Integer> result = new ArrayList<Integer>();
        signatures.forEach((id, signature) -> {
            if (signature.matches(required)) result.add(id);
        });
        return List.copyOf(result);
    }

    public synchronized <T extends Component> void bindComponent(int entity, T component) {
        Signature signature = requireAlive(entity);
        getSet(component.getClass()).createComponent(entity, component);
        signature.mix(engine.componentManager.getComponentSignature(component.getClass()));
        engine.systemManager.entitySignatureChanged(entity, signature);
        EventBus bus = EventBus.get("SystemBus");
        if (bus != null) bus.emit(new ComponentAddedEvent(entity, component));
    }

    public synchronized <T extends Component> void setComponent(int entity, T component) {
        requireAlive(entity);
        getSet(component.getClass()).setComponent(entity, component);
    }

    public synchronized <T extends Component> T getComponent(int entity, Class<T> type) {
        SparseSet<T> set = engine.componentManager.getComponentSparseSet(type);
        return set == null ? null : set.get(entity);
    }

    /** Removes and returns a component, or returns null if the live entity lacks it. */
    public synchronized <T extends Component> T removeComponent(int entity, Class<T> type) {
        Signature signature = requireAlive(entity);
        SparseSet<T> set = engine.componentManager.getComponentSparseSet(type);
        T component = set == null ? null : set.get(entity);
        if (component == null) return null;
        set.deleteComponent(entity);
        signature.remove(engine.componentManager.getComponentSignature(type));
        engine.systemManager.entitySignatureChanged(entity, signature);
        EventBus bus = EventBus.get("SystemBus");
        if (bus != null) bus.emit(new ComponentRemovedEvent(entity, component));
        return component;
    }

    private Signature requireAlive(int entity) {
        Signature signature = signatures.get(entity);
        if (signature == null) throw new IllegalArgumentException("Entity is not alive: " + entity);
        return signature;
    }

    private SparseSet<Component> getSet(Class<? extends Component> type) {
        @SuppressWarnings("unchecked")
        SparseSet<Component> set = (SparseSet<Component>) engine.componentManager.getComponentSparseSet(type);
        if (set == null) throw new IllegalArgumentException("Component is not registered: " + type.getName());
        return set;
    }
}
