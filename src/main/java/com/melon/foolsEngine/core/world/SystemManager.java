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

import com.melon.foolsEngine.core.ECS.system.ClientSystem;
import com.melon.foolsEngine.core.ECS.system.ServerSystem;
import com.melon.foolsEngine.core.ECS.system.System;
import com.melon.foolsEngine.core.FoolsEngine;
import com.melon.foolsEngine.core.annotation.InstanceBusSubscriber;
import com.melon.foolsEngine.core.events.EventBus;
import com.melon.foolsEngine.core.events.builtInEvents.SystemRegisteredEvent;
import com.melon.foolsEngine.core.events.builtInEvents.SystemUnregisteredEvent;
import com.melon.foolsEngine.api.util.Signature;
import com.melon.foolsEngine.api.util.logger.Logger;
import java.lang.reflect.Constructor;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SystemManager {

    private final Logger LOG = new Logger("SysMgr");

    public synchronized HashMap<Class<? extends System>, System> getRegisteredSystems() {
        return new LinkedHashMap<>(systems);
    }

    private final Map<Class<? extends System>, System<?>> systems = new LinkedHashMap<>();
    private List<System<?>> activeSystems = List.of();
    private Thread updateThread;
    private boolean runningSystems;
    private boolean changingSystems;
    private boolean closed;

    public synchronized HashMap<Class<? extends System>, Signature> getSystemSignatures() {
        HashMap<Class<? extends System>, Signature> snapshot = new HashMap<>();
        signatures.forEach((type, signature) -> snapshot.put(type, signature.copy()));
        return snapshot;
    }

    private final HashMap<Class<? extends System>, Signature> signatures = new HashMap<>();

    private final FoolsEngine Instance;

    public SystemManager(FoolsEngine engineInstance) {
        Instance = engineInstance;
    }

    FoolsEngine engine() {
        return Instance;
    }

    /** Registers and starts a system between updates or during the initial event phase. */
    public synchronized <T extends System<?>> T registerSystem(Class<T> systemClass) {
        checkLifecyclePhase();
        if (systems.containsKey(systemClass)) {
            throw new IllegalStateException("System already registered: " + systemClass.getName());
        }
        changingSystems = true;
        try {
            LOG.debug("Registering system %s", systemClass.getSimpleName());
            T system;
            if (ClientSystem.class.isAssignableFrom(systemClass)) {
                Constructor<T> ctor = systemClass.getDeclaredConstructor(FoolsEngine.class);
                ctor.setAccessible(true);
                system = ctor.newInstance(Instance);
            } else if (ServerSystem.class.isAssignableFrom(systemClass)) {
                system = constructServerSystem(systemClass);
            } else {
                throw new IllegalArgumentException("Unsupported system type: " + systemClass.getName());
            }

            try {
                Signature signature = system.genSignatureFromRequired(Instance.componentManager, Instance.MAX_COMPONENTS);
                for (int entity : Instance.entityManager.query()) {
                    if (Instance.entityManager.getSignature(entity).matches(signature)) system.entities.add(entity);
                }
                signatures.put(systemClass, signature);
                systems.put(systemClass, system);
                system.onStart();
                if (systemClass.isAnnotationPresent(InstanceBusSubscriber.class)) {
                    EventBus.addListener(system);
                }
            } catch (RuntimeException | Error failure) {
                systems.remove(systemClass);
                signatures.remove(systemClass);
                try {
                    stopSystem(system);
                } catch (RuntimeException | Error cleanup) {
                    if (failure != cleanup) failure.addSuppressed(cleanup);
                }
                throw failure;
            }

            activeSystems = List.copyOf(systems.values());
            EventBus bus = EventBus.get("SystemBus");
            if (bus != null) bus.emit(new SystemRegisteredEvent(this, system));
            LOG.debug("Registered system: %s", systemClass.getSimpleName());
            return system;
        } catch (ReflectiveOperationException e) {
            LOG.error("Failed to register system %s: %s", systemClass.getSimpleName(), e.toString());
            throw new RuntimeException(e);
        } finally {
            changingSystems = false;
        }
    }

    @SuppressWarnings("unchecked")
    private <T extends System<?>> T constructServerSystem(Class<T> systemClass) throws ReflectiveOperationException {
        Constructor<T> best = null;
        for (Constructor<?> c : systemClass.getDeclaredConstructors()) {
            Class<?>[] params = c.getParameterTypes();
            if (params.length == 0) continue;
            if (!FoolsEngine.class.isAssignableFrom(params[0])) continue;
            if (best == null || params.length < best.getParameterCount()) {
                best = (Constructor<T>) c;
            }
        }
        if (best == null) {
            throw new NoSuchMethodException(systemClass.getName() + ".(FoolsEngine, ...)");
        }
        best.setAccessible(true);
        Class<?>[] params = best.getParameterTypes();
        Object[] args = new Object[params.length];
        args[0] = Instance;
        return best.newInstance(args);
    }

    /** Removes and stops a system between updates or during the initial event phase. */
    public synchronized void unregisterSystem(Class<? extends System> systemClass) {
        checkLifecyclePhase();
        System<?> system = systems.get(systemClass);
        if (system == null) return;
        if (system.isPinned()) {
            throw new IllegalStateException(
                "Cannot unregister pinned system: " + systemClass.getSimpleName());
        }
        changingSystems = true;
        try {
            removeAndStop(system);
        } finally {
            changingSystems = false;
        }
    }

    private void removeAndStop(System<?> system) {
        systems.remove(system.getClass());
        signatures.remove(system.getClass());
        if (!closed) activeSystems = List.copyOf(systems.values());
        try {
            stopSystem(system);
        } finally {
            EventBus bus = EventBus.get("SystemBus");
            if (bus != null) bus.emit(new SystemUnregisteredEvent(this, system));
        }
    }

    private void stopSystem(System<?> system) {
        EventBus.removeListeners(system);
        try {
            system.onStop();
        } finally {
            EventBus.removeListeners(system);
            system.entities.clear();
        }
    }

    private void checkLifecyclePhase() {
        if (closed) throw new IllegalStateException("System manager is shut down");
        if (changingSystems || runningSystems || (updateThread != null && updateThread != Thread.currentThread())) {
            throw new IllegalStateException("Change system registration between updates or in the initial event phase");
        }
    }

    synchronized void beginUpdate() {
        checkLifecyclePhase();
        if (updateThread != null) throw new IllegalStateException("Update is already running");
        updateThread = Thread.currentThread();
    }

    synchronized List<System<?>> beginRunningSystems() {
        runningSystems = true;
        return activeSystems;
    }

    synchronized void endUpdate() {
        runningSystems = false;
        updateThread = null;
    }

    synchronized boolean beginShutdown() {
        if (closed) return false;
        if (updateThread != null || changingSystems) {
            throw new IllegalStateException("Shut down the scheduler between updates");
        }
        closed = true;
        return true;
    }

    synchronized void stopAllSystems() {
        Throwable failure = null;
        for (System<?> system : activeSystems.reversed()) {
            try {
                removeAndStop(system);
            } catch (RuntimeException | Error cleanup) {
                if (failure == null) failure = cleanup;
                else if (failure != cleanup) failure.addSuppressed(cleanup);
            }
        }
        activeSystems = List.of();
        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error error) throw error;
    }

    void removeEntity(int entity) {
        for (System system : systems.values()) {
            system.entities.remove(entity);
        }
    }

    public void entitySignatureChanged(int entity, Signature entitySignature) {
        if (entitySignature==null) throw new NullPointerException("entitySignature is null");
        for (Class<? extends System> systemClasses : systems.keySet()) {
            System system = systems.get(systemClasses);
            Signature systemSig = signatures.get(systemClasses);
            if (entitySignature.matches(systemSig))
                system.entities.add(entity);
            else
                system.entities.remove(entity);
        }

    }
}
