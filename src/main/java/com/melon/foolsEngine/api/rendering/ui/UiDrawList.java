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

import com.melon.foolsEngine.api.rendering.resource.texture.Texture;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;

/** Frame-local UI commands. Rectangles use top-left framebuffer pixel coordinates. */
public final class UiDrawList {
    public record WorldAnchor(float x, float y, float z) {
        public WorldAnchor {
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
                throw new IllegalArgumentException("UI anchor must be finite");
            }
        }
    }

    public record Color(float r, float g, float b, float a) {
        public static final Color WHITE = new Color(1, 1, 1, 1);

        public Color {
            if (!valid(r) || !valid(g) || !valid(b) || !valid(a)) {
                throw new IllegalArgumentException("UI colors must be between 0 and 1");
            }
        }

        private static boolean valid(float value) {
            return value >= 0 && value <= 1;
        }
    }

    /**
     * A colored or textured quad. A world anchor projects to a pixel origin;
     * x and y then act as pixel offsets from that origin.
     */
    public record Quad(float x, float y, float width, float height, Color color,
                       Texture texture, int layer, WorldAnchor anchor) {
        public Quad {
            Objects.requireNonNull(color, "color");
            if (!Float.isFinite(x) || !Float.isFinite(y) ||
                    !Float.isFinite(width) || !Float.isFinite(height) || width < 0 || height < 0) {
                throw new IllegalArgumentException("Invalid UI rectangle");
            }
        }

        public Quad(float x, float y, float width, float height, Color color, int layer) {
            this(x, y, width, height, color, null, layer, null);
        }

        public Quad at(WorldAnchor position) {
            return new Quad(x, y, width, height, color, texture, layer, Objects.requireNonNull(position));
        }
    }

    private final List<Quad> commands = new ArrayList<>();
    private final IdentityHashMap<Quad, Object> targets = new IdentityHashMap<>();
    private final List<Hit> presented = new ArrayList<>();

    private record Hit(Object id, float x, float y, float width, float height) {
        boolean contains(float px, float py) {
            return px >= x && py >= y && px < x + width && py < y + height;
        }
    }

    /** Registers a hit area in the same coordinate space and order as drawn quads. */
    public void hitRegion(Object id, Quad bounds) {
        Quad region = new Quad(bounds.x(), bounds.y(), bounds.width(), bounds.height(),
                bounds.color(), null, bounds.layer(), bounds.anchor());
        targets.put(region, Objects.requireNonNull(id, "id"));
        submit(region);
    }

    /** Blocks hits on items behind these bounds without exposing an interactive target. */
    public void blockPointer(Quad bounds) {
        hitRegion(UiInteraction.BLOCKED, bounds);
    }

    /** Called by the renderer after resolving the frame's UI projection. */
    public void beginPresentation() {
        presented.clear();
    }

    /** Records a resolved hit area and returns true when this quad is interaction-only. */
    public boolean presentHitRegion(Quad quad, float x, float y, int width, int height) {
        Object target = targets.get(quad);
        if (target == null) return false;
        float left = Math.max(x, 0);
        float top = Math.max(y, 0);
        float right = Math.min(x + quad.width(), width);
        float bottom = Math.min(y + quad.height(), height);
        if (left < right && top < bottom) {
            presented.add(new Hit(target, left, top, right - left, bottom - top));
        }
        return true;
    }

    Object targetAt(float x, float y) {
        for (int i = presented.size() - 1; i >= 0; i--) {
            Hit hit = presented.get(i);
            if (hit.contains(x, y)) return hit.id;
        }
        return null;
    }

    boolean presented(Object id) {
        return presented.stream().anyMatch(hit -> hit.id.equals(id));
    }

    public void submit(Quad quad) {
        commands.add(Objects.requireNonNull(quad, "quad"));
    }

    public void rectangle(float x, float y, float width, float height, Color color, int layer) {
        submit(new Quad(x, y, width, height, color, layer));
    }

    public void image(float x, float y, float width, float height, Texture texture, int layer) {
        submit(new Quad(x, y, width, height, Color.WHITE, Objects.requireNonNull(texture), layer, null));
    }

    /** Ascending layer order, preserving submission order for ties. */
    public List<Quad> orderedCommands() {
        ArrayList<Quad> sorted = new ArrayList<>(commands);
        sorted.sort(Comparator.comparingInt(Quad::layer));
        return List.copyOf(sorted);
    }

    public boolean isEmpty() { return commands.isEmpty(); }

    public void clear() {
        commands.clear();
        targets.clear();
        presented.clear();
    }
}
