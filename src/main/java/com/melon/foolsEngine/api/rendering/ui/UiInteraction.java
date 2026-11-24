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
package com.melon.foolsEngine.api.rendering.ui;

import java.util.Objects;

/** Tracks primary-button interaction against the most recently presented UI. */
public final class UiInteraction {
    static final Object BLOCKED = new Object();
    private Object hovered;
    private Object pressed;
    private Object clicked;
    private boolean down;

    /**
     * Update once after polling input. Coordinates are top-left framebuffer pixels.
     * Pass focused=false when the window loses focus or the pointer is unavailable.
     */
    public void update(UiDrawList frame, float x, float y, boolean primaryDown, boolean focused) {
        clicked = null;
        Object hit = focused ? frame.targetAt(x, y) : null;
        hovered = hit == BLOCKED ? null : hit;
        if (!focused || (pressed != null && !frame.presented(pressed))) {
            pressed = null;
        }
        if (focused && primaryDown && !down) {
            pressed = hovered;
        } else if (!primaryDown && down) {
            if (pressed != null && pressed.equals(hovered)) {
                clicked = pressed;
            }
            pressed = null;
        }
        down = primaryDown;
    }

    public Object hit() { return hovered; }
    public boolean isHovered(Object id) { return id != null && Objects.equals(hovered, id); }
    public boolean isPressed(Object id) { return id != null && Objects.equals(pressed, id); }
    public boolean isClicked(Object id) { return id != null && Objects.equals(clicked, id); }
}
