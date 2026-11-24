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
package com.melon.foolsEngine.api.input;

import org.joml.Vector2f;

import java.nio.ShortBuffer;

/** A caller-owned, running capture stream of signed 16-bit mono PCM. */
public interface MicrophoneInput extends InputDevice<Void>, AutoCloseable {
    int sampleRate();

    /**
     * Reads available samples without waiting. Writes at most the remaining
     * capacity of the direct, writable, native-order destination, advances its
     * position, and returns the number written. Zero means no data is available.
     * Reads consume the stream. Use one reader and distribute samples separately
     * if multiple systems need them.
     */
    int read(ShortBuffer destination);

    @Override void close();
    @Override default boolean getButton(FoolsEngineKeyCode id) { return false; }
    @Override default float getAxis1D(FoolsEngineKeyCode id) { return 0; }
    @Override default float getAxis1DDelta(FoolsEngineKeyCode id) { return 0; }
    @Override default Vector2f getAxis2D(FoolsEngineKeyCode id) { return new Vector2f(); }
    @Override default Vector2f getAxis2DDelta(FoolsEngineKeyCode id) { return new Vector2f(); }
    @Override default void beginFrame() {}
    @Override default void endFrame() {}
    @Override default void attachEnvironment(Void environment) {}
    @Override default void detachEnvironment() { close(); }
    @Override default void flushDeltas() {}
}
