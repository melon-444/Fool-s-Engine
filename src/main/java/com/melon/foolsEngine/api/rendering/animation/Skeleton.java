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
package com.melon.foolsEngine.api.rendering.animation;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import java.util.List;

/** Parent-first node hierarchy, including nodes that do not weight any vertices. */
public record Skeleton(List<Joint> joints) {
    public Skeleton {
        joints = List.copyOf(joints);
        for (int i = 0; i < joints.size(); i++) {
            int parent = joints.get(i).parent();
            if (parent < -1 || parent >= i) {
                throw new IllegalArgumentException("Skeleton parents must precede their children");
            }
        }
    }

    public record Joint(String name, int parent, Matrix4fc bindLocal) {
        public Joint {
            bindLocal = new Matrix4f(bindLocal);
        }

        @Override
        public Matrix4fc bindLocal() {
            return new Matrix4f(bindLocal);
        }
    }
}
