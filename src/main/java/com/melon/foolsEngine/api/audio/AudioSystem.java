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
package com.melon.foolsEngine.api.audio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Owns a collection of audio resources independently of the graphics backend. */
public interface AudioSystem extends AutoCloseable {
    /** Decodes a short sound into memory. The caller owns the input stream. */
    AudioClip load(InputStream input) throws IOException;

    default AudioClip load(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path)) {
            return load(input);
        }
    }

    /** Creates an independent playback instance for a clip from this system. */
    AudioSource createSource(AudioClip clip);

    /** Stops playback and releases all sources and clips. Safe to call twice. */
    @Override
    void close();
}
