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

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;

/** Joint tracks indexed by skeleton node, with all timestamps in seconds. */
public record AnimationClip(String name, double durationSeconds, Map<Integer, Track> tracks) {
    public AnimationClip {
        if (!Double.isFinite(durationSeconds) || durationSeconds < 0) {
            throw new IllegalArgumentException("Invalid animation duration");
        }
        tracks = Map.copyOf(tracks);
    }

    public record Track(List<VectorKey> positions, List<RotationKey> rotations, List<VectorKey> scales) {
        public Track {
            positions = List.copyOf(positions);
            rotations = List.copyOf(rotations);
            scales = List.copyOf(scales);
        }
    }

    public record VectorKey(double time, float x, float y, float z) {
        Vector3f set(Vector3f out) {
            return out.set(x, y, z);
        }
    }

    public record RotationKey(double time, float x, float y, float z, float w) {
        Quaternionf set(Quaternionf out) {
            return out.set(x, y, z, w).normalize();
        }
    }
}
