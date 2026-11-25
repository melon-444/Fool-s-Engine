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
package com.melon.foolsEngine.core.ECS.system;

import com.melon.foolsEngine.api.rendering.render.RenderScene;
import com.melon.foolsEngine.api.rendering.ui.UiDrawList;
import com.melon.foolsEngine.api.rendering.ui.UiDrawList.WorldAnchor;
import com.melon.foolsEngine.core.ECS.basicComponents.TransformComponent;
import com.melon.foolsEngine.core.ECS.basicComponents.UiComponent;
import com.melon.foolsEngine.core.FoolsEngine;
import com.melon.foolsEngine.api.util.SparseSet;
import org.joml.Vector3f;

public final class UiCollector extends ClientSystem {
    private final SparseSet<UiComponent> components;
    private final SparseSet<TransformComponent> transforms;
    private final Vector3f anchor = new Vector3f();

    public UiCollector(FoolsEngine engine) {
        super(engine);
        engine.componentManager.registerComponent(UiComponent.class);
        requiredComponents.add(UiComponent.class);
        components = getSparseSet(UiComponent.class);
        transforms = getSparseSet(TransformComponent.class);
    }

    @Override
    public void update(float dt, RenderScene scene) {
        for (int entity : entities.stream().sorted().toList()) {
            UiComponent ui = components.getComponent(entity);
            if (ui == null || !ui.visible) {
                continue;
            }
            WorldAnchor worldAnchor = null;
            if (ui.followTransform) {
                TransformComponent transform = transforms.getComponent(entity);
                if (transform == null) {
                    continue;
                }
                anchor.set(ui.offsetX, ui.offsetY, ui.offsetZ);
                transform.getMatrix().transformPosition(anchor);
                worldAnchor = new WorldAnchor(anchor.x, anchor.y, anchor.z);
            }
            for (UiDrawList.Quad quad : ui.getQuads()) {
                scene.ui().submit(worldAnchor == null ? quad : quad.at(worldAnchor));
            }
            if (ui.hitBounds != null && ui.hitId != null) {
                scene.ui().hitRegion(ui.hitId, worldAnchor == null ? ui.hitBounds : ui.hitBounds.at(worldAnchor));
            }
        }
    }
}
