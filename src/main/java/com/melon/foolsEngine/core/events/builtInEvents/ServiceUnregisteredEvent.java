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
package com.melon.foolsEngine.core.events.builtInEvents;

import com.melon.foolsEngine.core.FoolsEngine;
import com.melon.foolsEngine.core.events.Event;

/**
 * Queued on {@code SystemBus} after a service instance is removed or replaced.
 * The event carries the removed instance even if another service is already registered for the type.
 */
public final class ServiceUnregisteredEvent extends Event {
    public final FoolsEngine engine;
    public final Class<?> serviceType;
    public final Object service;

    public ServiceUnregisteredEvent(FoolsEngine engine, Class<?> serviceType, Object service) {
        this.engine = engine;
        this.serviceType = serviceType;
        this.service = service;
    }
}
