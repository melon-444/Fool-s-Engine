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
package com.melon.foolsEngine.api.util;

import com.melon.foolsEngine.api.rendering.resource.texture.TextureManager;

/**
 * Controls how {@link TextureManager} handles images whose dimensions
 * differ from the target texture-array size.
 */
public enum LoadMode {
    /** Scale the image to fit the array dimensions (nearest-neighbor). Default. */
    STRETCH,

    /**
     * If the image is larger: crop the top-left region to fit.
     * If smaller: wrap the remaining area using the configured {@link WrapMode}.
     */
    CROP_WRAP,

    /** Reject images whose dimensions differ from the array. */
    STRICT
}
