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

import com.melon.foolsEngine.core.ECS.system.System;
import com.melon.foolsEngine.core.events.Event;
import com.melon.foolsEngine.core.world.SystemManager;

/** Queued after an instance is removed and its stop hook has run. */
public class SystemUnregisteredEvent extends Event {
    public final SystemManager systemManager;
    public final Class<? extends System> systemClass;
    public final System<?> system;

    /** @deprecated Supply the removed instance and its manager. */
    @Deprecated
    public SystemUnregisteredEvent(Class<? extends System> systemClass) {
        this(null, systemClass, null);
    }

    public SystemUnregisteredEvent(SystemManager systemManager, System<?> system) {
        this(systemManager, system.getClass(), system);
    }

    private SystemUnregisteredEvent(SystemManager systemManager, Class<? extends System> systemClass,
                                    System<?> system) {
        this.systemManager = systemManager;
        this.systemClass = systemClass;
        this.system = system;
    }
}
