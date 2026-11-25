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

import com.melon.foolsEngine.api.util.SignalType;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FixedStepInputTest {
    @Test
    void buffersShortTapsAndDeltasAcrossFramesWithoutRepeatingThemDuringCatchup() {
        var input = new InputManager();
        var device = new Device();
        input.register(device);
        var interact = Action.of(SignalType.BUTTON);
        var exit = Action.of(SignalType.BUTTON);
        var look = Action.of(SignalType.AXIS_2DDel);
        assertNotSame(interact, exit);
        input.bind(device, FoolsEngineKeyCode.E, interact);
        input.bind(device, FoolsEngineKeyCode.ESC, exit);
        input.bind(device, FoolsEngineKeyCode.CURSOR, look);
        device.presses = 2; // Both presses and releases occurred before the sample.
        device.delta.set(2, 3);
        input.sampleFrame(true);
        assertTrue(input.isActionPressed(interact));
        assertFalse(input.isActionDown(interact));
        assertFalse(input.isActionPressed(exit));
        device.delta.set(1, 4);
        input.sampleFrame(true); // A second render frame, still no simulation step.

        input.beginFixedStep(true);
        assertTrue(input.isFixedActionPressed(interact));
        assertTrue(input.isFixedActionPressed(interact)); // Another system sees the same step.
        assertEquals(new Vector2f(3, 7), input.getFixedActionAxis2DDelta(look));
        input.endFixedStep();
        input.beginFixedStep(true);
        assertTrue(input.isFixedActionPressed(interact));
        assertEquals(new Vector2f(), input.getFixedActionAxis2DDelta(look));
        input.endFixedStep();
        input.beginFixedStep(true);
        assertFalse(input.isFixedActionPressed(interact));
        input.endFixedStep();

        device.presses = 1;
        input.sampleFrame(false);
        input.beginFixedStep(true);
        assertFalse(input.isFixedActionPressed(interact));
    }

    private static final class Device implements InputDevice<Void> {
        int presses;
        final Vector2f delta = new Vector2f();
        @Override public boolean getButton(FoolsEngineKeyCode id) { return false; }
        @Override public int getButtonPressCount(FoolsEngineKeyCode id) {
            return id == FoolsEngineKeyCode.E ? presses : 0;
        }
        @Override public float getAxis1D(FoolsEngineKeyCode id) { return 0; }
        @Override public float getAxis1DDelta(FoolsEngineKeyCode id) { return 0; }
        @Override public Vector2f getAxis2D(FoolsEngineKeyCode id) { return new Vector2f(); }
        @Override public Vector2f getAxis2DDelta(FoolsEngineKeyCode id) { return delta; }
        @Override public void beginFrame() {}
        @Override public void endFrame() { presses = 0; delta.zero(); }
        @Override public void attachEnvironment(Void env) {}
        @Override public void detachEnvironment() {}
        @Override public void flushDeltas() { delta.zero(); }
    }
}
