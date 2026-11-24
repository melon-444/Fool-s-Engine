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

import com.melon.foolsEngine.api.audio.AudioClip;
import org.junit.jupiter.api.Test;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class AudioSystemTest {
    @Test
    void loadsWavWithoutOpeningDeviceAndRejectsForeignOrClosedClips() throws IOException {
        AudioFormat format = new AudioFormat(8000, 16, 1, true, false);
        var wave = new ByteArrayOutputStream();
        try (var pcm = new AudioInputStream(new ByteArrayInputStream(new byte[1600]), format, 800)) {
            javax.sound.sampled.AudioSystem.write(pcm, AudioFileFormat.Type.WAVE, wave);
        }

        var input = new ByteArrayInputStream(wave.toByteArray()) {
            @Override public void close() {
                fail("Loading a clip must leave the caller's stream open");
            }
        };
        APIFactory factory = APIBuilder.builder().OpenGL().JavaSound().create();
        assertTrue(factory.supportsAudio());
        try (var audio = factory.createAudioSystem(); var other = factory.createAudioSystem()) {
            AudioClip clip = audio.load(input);
            assertEquals(0.1, clip.durationSeconds(), 0.000001);
            assertThrows(IllegalArgumentException.class, () -> other.createSource(clip));
            clip.close();
            clip.close();
            assertThrows(IllegalArgumentException.class, () -> audio.createSource(clip));
        }
    }

    @Test
    void builderRequiresGraphicsAndLeavesAudioOptional() {
        assertThrows(IllegalStateException.class, () -> APIBuilder.builder().JavaSound().create());
        assertThrows(IllegalStateException.class, () -> APIBuilder.builder().OpenGL().Vulkan());
        assertThrows(IllegalStateException.class, () -> APIBuilder.builder().JavaSound().JavaSound());
        assertThrows(UnsupportedOperationException.class, () -> APIBuilder.builder().Vulkan().create());

        APIFactory factory = APIBuilder.builder().OpenGL().create();
        assertFalse(factory.supportsAudio());
        assertThrows(UnsupportedOperationException.class, factory::createAudioSystem);
    }

    @Test
    @SuppressWarnings("deprecation")
    void legacyOpenGlStillProvidesDefaultAudio() {
        APIFactory factory = InternalFactoryStub.OpenGLINSTANCE();
        assertSame(factory, InternalFactoryStub.OpenGLINSTANCE());
        assertTrue(factory.supportsAudio());
        try (var audio = factory.createAudioSystem()) {
            assertNotNull(audio);
        }
    }
}
