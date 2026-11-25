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

import com.melon.foolsEngine.core.ECS.basicComponents.*;
import com.melon.foolsEngine.core.ECS.basicComponents.Component;
import com.melon.foolsEngine.core.FoolsEngine;
import com.melon.foolsEngine.core.events.EventBus;
import com.melon.foolsEngine.core.events.builtInEvents.ComponentRemovedEvent;
import com.melon.foolsEngine.api.util.Signature;
import com.melon.foolsEngine.api.util.SparseSet;
import java.util.HashMap;

public class ComponentManager {
    private final HashMap<Class<? extends Component>, Signature> componentSignature = new HashMap<>();

    private final HashMap<Class<? extends Component>, SparseSet<? extends Component>> componentSparseSetMap = new HashMap<>();

    private int nextComponentType = 0;

    private final FoolsEngine Instance;

    public ComponentManager(FoolsEngine engineInstance) {

        this.Instance = engineInstance;
        //register basic components
        registerComponent(TransformComponent.class);
        registerComponent(CameraComponent.class);
        registerComponent(LightComponent.class);
        registerComponent(RenderableComponent.class);
        registerComponent(LightEnvComponent.class);
        registerComponent(TextureManagerComponent.class);
        registerComponent(MaterialComponent.class);
        registerComponent(RenderContextComponent.class);
        registerComponent(RenderPassComponent.class);
        if (!engineInstance.isServer) registerComponent(SkeletalAnimationComponent.class);
    }

    public void registerComponent(Class<? extends Component> componentClass) {
        //check if component exists
        if(checkComponentType(componentClass)) return;

        Signature signature = new Signature(Instance.MAX_COMPONENTS);
        signature.set(nextComponentType);

        componentSignature.put(componentClass, signature);

        componentSparseSetMap.put(componentClass, new SparseSet<>(Instance.MAX_ENTITIES, componentClass));

        nextComponentType++;
    }

    private boolean checkComponentType(Class<? extends Component> componentClass) {
        return componentSignature.containsKey(componentClass);
    }

    public Signature getComponentSignature(Class<? extends Component> componentClass) {
        return componentSignature.get(componentClass);
    }

    /** @deprecated Entity IDs no longer move when another entity is removed. */
    @Deprecated
    public void clearComponentFromSet(int entityID, int lastIndex) {
        clearComponentFromSet(entityID);
    }

    void clearComponentFromSet(int entityID) {
        EventBus bus = EventBus.get("SystemBus");
        for (SparseSet<? extends Component> set : componentSparseSetMap.values()) {
            Component component = set.get(entityID);
            if (component == null) continue;
            set.deleteComponent(entityID);
            if (bus != null) bus.emit(new ComponentRemovedEvent(entityID, component));
        }
    }

    public <T extends Component> SparseSet<T> getComponentSparseSet(Class<T> componentClass) {
        @SuppressWarnings("unchecked")
        SparseSet<T> tSparseSet = (SparseSet<T>) componentSparseSetMap.get(componentClass);
        return tSparseSet;
    }

    public HashMap<Class<? extends Component>, SparseSet<? extends Component>> getComponentMap() {
        return componentSparseSetMap;
    }
}
