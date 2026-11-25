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

import com.melon.foolsEngine.api.APIFactory;
import com.melon.foolsEngine.api.InternalFactoryStub;
import com.melon.foolsEngine.api.rendering.render.GraphicsContext;
import com.melon.foolsEngine.api.rendering.render.RenderFrame;
import com.melon.foolsEngine.api.windows.Window;
import com.melon.foolsEngine.core.ECS.entity.EntityFactory;
import com.melon.foolsEngine.core.events.EventBus;
import com.melon.foolsEngine.core.events.builtInEvents.ServiceRegisteredEvent;
import com.melon.foolsEngine.core.events.builtInEvents.ServiceUnregisteredEvent;
import com.melon.foolsEngine.core.world.*;
import com.melon.foolsEngine.api.util.logger.Logger;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@com.melon.foolsEngine.core.annotation.EventBus(id="SystemBus")
public class FoolsEngine {
    public final EntityManager entityManager;
    public final EntityFactory entityFactory;
    public final ComponentManager componentManager;
    public final SystemManager systemManager;
    public final EntityFactory factory;
    public final RenderFrame frame;
    public final APIFactory serviceFactory;
    public final SystemScheduler systemScheduler;
    public final boolean isServer;

    public final Logger LOGGER = new Logger("SYSTEM");

    public final int MAX_ENTITIES;
    public final int MAX_COMPONENTS;

    public final boolean REVERSE_Z = true;

    public int width;
    public int height;
    public float aspect;

    public float FOV;
    public float Z_NEAR = 0.01f;
    public float Z_FAR = 1E10f;

    public Window mainWindow;

    private final Map<Class<?>, Object> services = new ConcurrentHashMap<>();

    /**
     * Registers or replaces an engine-wide service and returns the supplied instance.
     * Replacement queues removal of the previous instance before registration of the new one.
     * Registering the same instance again has no effect.
     */
    public <T> T registerService(Class<T> type, T instance) {
        Objects.requireNonNull(type, "type");
        type.cast(Objects.requireNonNull(instance, "instance"));
        synchronized (services) {
            Object previous = services.put(type, instance);
            if (previous != instance) {
                EventBus bus = EventBus.get("SystemBus");
                if (bus != null) {
                    if (previous != null) bus.emit(new ServiceUnregisteredEvent(this, type, previous));
                    bus.emit(new ServiceRegisteredEvent(this, type, instance));
                }
            }
        }
        return instance;
    }

    /** Returns the registered service of the given type, or null. */
    public <T> T getService(Class<T> type) {
        return type.cast(services.get(type));
    }

    /**
     * Removes and returns the registered service, or null if absent.
     * The service owner remains responsible for closing it.
     */
    public <T> T unregisterService(Class<T> type) {
        Objects.requireNonNull(type, "type");
        synchronized (services) {
            return type.cast(removeService(type));
        }
    }

    /**
     * Removes the service only if it is the exact supplied instance.
     * Owners can use this overload to avoid removing a replacement.
     */
    public <T> boolean unregisterService(Class<T> type, T expected) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(expected, "expected");
        synchronized (services) {
            if (services.get(type) != expected) return false;
            removeService(type);
            return true;
        }
    }

    private Object removeService(Class<?> type) {
        Object service = services.remove(type);
        if (service != null) {
            EventBus bus = EventBus.get("SystemBus");
            if (bus != null) bus.emit(new ServiceUnregisteredEvent(this, type, service));
        }
        return service;
    }

    @Deprecated
    FoolsEngine(int maxEntities, int maxComponents, int windowWidth, int windowHeight, boolean isServer) {
        this(maxEntities, maxComponents, windowWidth, windowHeight, isServer, isServer?null:InternalFactoryStub.defaultInstance());
    }

    FoolsEngine(int maxEntities, int maxComponents, int windowWidth, int windowHeight, boolean isServer,
                APIFactory apiFactory) {
        this.isServer = isServer;
        LOGGER.info("Booting FoolsEngine | entities=%d components=%d mode=%s", maxEntities, maxComponents,
                isServer ? "SERVER" : "CLIENT");
        this.serviceFactory = isServer?null:java.util.Objects.requireNonNull(apiFactory, "apiFactory");
        this.MAX_ENTITIES = maxEntities;
        this.MAX_COMPONENTS = maxComponents;
        this.entityManager = new EntityManager(this);
        this.componentManager = new ComponentManager(this);
        this.systemManager = new SystemManager(this);
        this.factory = new EntityFactory(this);
        this.entityFactory = new EntityFactory(this);
        this.width = windowWidth;
        this.height = windowHeight;
        LOGGER.debug("Managers initialized");

        if (!isServer) {
            LOGGER.info("Initializing client subsystems");
            this.frame = serviceFactory.getRenderFrame();
            mainWindow = serviceFactory.getWindowsManager().createWindow();
            mainWindow.setSize(windowWidth, windowHeight);
            LOGGER.debug("Window created | %dx%d", windowWidth, windowHeight);
            frame.init();
            LOGGER.debug("RenderFrame initialized");
            this.systemScheduler = new SystemScheduler(frame, (GraphicsContext) mainWindow,systemManager);
            LOGGER.debug("SystemScheduler created");
            com.melon.foolsEngine.core.bootstrap.BuiltinClientSystems
                    .register(systemManager);
            LOGGER.debug("Systems registered");
        } else {
            this.frame = null;
            this.systemScheduler = new SystemScheduler(systemManager);
            LOGGER.debug("Headless SystemScheduler created");
        }
        LOGGER.info("Boot complete");
    }

    /**
     * Update setting in files, currently they are merely useless.
     * TODO:make it useful
     */
    public void updateSettings() {
        aspect = (float) width / (float) height;
        FOV = 40.0f;
    }

}
