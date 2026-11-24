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

/** A playback instance with its own cursor and settings. */
public interface AudioSource extends AutoCloseable {
    /** Starts from the beginning, including when already playing. */
    void play();

    void pause();

    /** Continues a paused source. Has no effect on a stopped source. */
    void resume();

    /** Stops and resets the playback cursor. */
    void stop();

    boolean isPlaying();

    /** Sets looping for the next play or resume. */
    void setLooping(boolean looping);

    /** Sets linear gain from 0 (minimum) to 1 (unchanged), subject to device limits. */
    void setVolume(float volume);

    /** Stops playback and releases this source. Safe to call twice. */
    @Override
    void close();
}
