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

import com.melon.foolsEngine.api.rendering.resource.*;
import com.melon.foolsEngine.api.rendering.shader.ShaderPass;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RenderingPolicyTest {
    @Test void capacityFailureDoesNotMutateLights() {
        LightEnvironment env = new LightEnvironment(1);
        Light light = Light.point(new Vector3f(1), new Vector3f(), 1);
        env.add(light);
        assertThrows(IllegalStateException.class, () -> env.add(Light.point(new Vector3f(1), new Vector3f(), 1)));
        assertEquals(1, env.size());
        env.remove(light);
        env.remove(light);
        assertEquals(0, env.size());
    }
    @Test void renderingPoliciesAreIndependent() {
        ShaderPass pass = ShaderPass.core().transparent().sort(ShaderPass.SortMode.BATCHED)
                .depthWrite(true).depthTest(false).build();
        assertEquals(ShaderPass.SortMode.BATCHED, pass.sortMode());
        assertTrue(pass.depthWrite());
        assertFalse(pass.depthTest());
        assertEquals(ShaderPass.BlendMode.ALPHA_BLEND, pass.blendMode());
        assertEquals(ShaderPass.SortMode.BATCHED, ShaderPass.core().additive().build().sortMode());
    }
}
