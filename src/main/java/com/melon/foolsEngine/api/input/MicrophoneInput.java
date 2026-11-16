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
