package com.melon.foolsEngine.backend.OpenAL;

import com.melon.foolsEngine.api.input.MicrophoneInput;

import java.nio.ByteOrder;
import java.nio.ShortBuffer;

import static org.lwjgl.openal.AL10.AL_FORMAT_MONO16;
import static org.lwjgl.openal.ALC10.ALC_NO_ERROR;
import static org.lwjgl.openal.ALC10.alcGetError;
import static org.lwjgl.openal.ALC10.alcGetInteger;
import static org.lwjgl.openal.ALC11.*;

/** Opens OpenAL capture independently of any playback device or context. */
public final class OpenALCapture {
    private OpenALCapture() {}

    public static MicrophoneInput openDefault(int sampleRate, int bufferSamples) {
        if (sampleRate <= 0 || bufferSamples <= 0 || bufferSamples > Integer.MAX_VALUE / Short.BYTES) {
            throw new IllegalArgumentException("Invalid microphone sample rate or buffer size");
        }
        long device = alcCaptureOpenDevice((CharSequence) null, sampleRate, AL_FORMAT_MONO16, bufferSamples);
        if (device == 0) throw new IllegalStateException("Cannot open the default microphone at " + sampleRate + " Hz");
        try {
            alcCaptureStart(device);
            checkError(device, "start");
            return new Capture(device, sampleRate);
        } catch (RuntimeException | Error failure) {
            if (!alcCaptureCloseDevice(device)) {
                failure.addSuppressed(new IllegalStateException("Cannot close the microphone after startup failed"));
            }
            throw failure;
        }
    }

    private static void checkError(long device, String operation) {
        int error = alcGetError(device);
        if (error != ALC_NO_ERROR) {
            throw new IllegalStateException("OpenAL microphone " + operation + " failed: 0x" + Integer.toHexString(error));
        }
    }

    private static final class Capture implements MicrophoneInput {
        private long device;
        private final int sampleRate;

        private Capture(long device, int sampleRate) {
            this.device = device;
            this.sampleRate = sampleRate;
        }

        @Override public int sampleRate() { return sampleRate; }

        @Override
        public synchronized int read(ShortBuffer destination) {
            if (device == 0) throw new IllegalStateException("Microphone is closed");
            if (!destination.isDirect() || destination.isReadOnly() || destination.order() != ByteOrder.nativeOrder()) {
                throw new IllegalArgumentException("Microphone requires a writable direct buffer in native byte order");
            }
            int available = alcGetInteger(device, ALC_CAPTURE_SAMPLES);
            checkError(device, "query");
            int count = Math.min(available, destination.remaining());
            if (count == 0) return 0;
            alcCaptureSamples(device, destination, count);
            checkError(device, "read");
            destination.position(destination.position() + count);
            return count;
        }

        @Override
        public synchronized void close() {
            if (device == 0) return;
            alcCaptureStop(device);
            if (!alcCaptureCloseDevice(device)) throw new IllegalStateException("Cannot close the microphone");
            device = 0;
        }
    }
}
