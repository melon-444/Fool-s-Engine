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
package com.melon.foolsEngine.api;

import com.melon.foolsEngine.api.rendering.ui.UiDrawList;
import com.melon.foolsEngine.api.rendering.ui.UiInteraction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UiInteractionTest {
    @Test
    void onlyTheTopPresentedTargetReceivesAClick() {
        var list = new UiDrawList();
        var ui = new UiInteraction();
        var white = UiDrawList.Color.WHITE;
        list.hitRegion("model", new UiDrawList.Quad(0, 0, 30, 30, white, 0));
        list.blockPointer(new UiDrawList.Quad(0, 0, 20, 20, white, 1));
        list.hitRegion("button", new UiDrawList.Quad(5, 5, 10, 10, white, 2));
        list.beginPresentation();
        for (var quad : list.orderedCommands()) {
            list.presentHitRegion(quad, quad.x(), quad.y(), 40, 40);
        }
        ui.update(list, 2, 2, false, true);
        assertNull(ui.hit());
        ui.update(list, 6, 6, true, true);
        assertTrue(ui.isHovered("button"));
        assertTrue(ui.isPressed("button"));
        ui.update(list, 25, 25, false, true);
        assertTrue(ui.isHovered("model"));
        assertFalse(ui.isClicked("model"));
        assertFalse(ui.isClicked("button"));
        ui.update(list, 6, 6, true, true);
        ui.update(list, 6, 6, false, true);
        assertTrue(ui.isClicked("button"));
        ui.update(list, 6, 6, true, true);
        ui.update(list, 6, 6, true, false);
        ui.update(list, 6, 6, false, true);
        assertFalse(ui.isClicked("button"));
    }
}
