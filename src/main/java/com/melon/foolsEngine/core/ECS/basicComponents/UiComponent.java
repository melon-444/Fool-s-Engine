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
package com.melon.foolsEngine.core.ECS.basicComponents;

import com.melon.foolsEngine.api.rendering.ui.UiDrawList;
import java.util.List;

/** UI quads sharing an optional anchor on the entity's world transform. */
public final class UiComponent extends Component {
    private List<UiDrawList.Quad> quads;
    public boolean visible = true;
    public boolean followTransform;
    public float offsetX;
    public float offsetY;
    public float offsetZ;
    /** Optional hit bounds and stable ID for this component's group of quads. */
    public UiDrawList.Quad hitBounds;
    public Object hitId;

    public UiComponent(UiDrawList.Quad quad) {
        setQuad(quad);
    }

    public UiDrawList.Quad getQuad() { return quads.getFirst(); }

    public void setQuad(UiDrawList.Quad quad) {
        quads = List.of(quad);
    }

    public List<UiDrawList.Quad> getQuads() {
        return quads;
    }

    public void setQuads(List<UiDrawList.Quad> quads) {
        if (quads.isEmpty()) {
            throw new IllegalArgumentException("UI component requires at least one quad");
        }
        this.quads = List.copyOf(quads);
    }
}
