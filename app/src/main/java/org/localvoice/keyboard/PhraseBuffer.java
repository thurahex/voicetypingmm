package org.localvoice.keyboard;

import java.util.Arrays;
import java.util.function.Consumer;

/** Splits the microphone stream on pauses, with a fixed upper bound on preview latency. */
final class PhraseBuffer {
    private static final int RATE = 16000;
    private static final int MIN = RATE / 4;
    private static final int MAX = RATE * 5;
    private static final int PAUSE = RATE * 6 / 10;
    private static final int PREROLL = RATE / 5;
    private static final double VOICE_RMS = 65;

    private final short[] samples = new short[MAX];
    private final Consumer<short[]> output;
    private int size;
    private int speechStart = -1;
    private int quiet;

    PhraseBuffer(Consumer<short[]> output) {
        this.output = output;
    }

    void append(short[] frame, int count) {
        long energy = 0;
        for (int i = 0; i < count; i++) energy += (long) frame[i] * frame[i];
        boolean voiced = energy >= VOICE_RMS * VOICE_RMS * count;
        for (int offset = 0; offset < count;) {
            if (voiced && speechStart < 0) speechStart = size;
            int copied = Math.min(count - offset, MAX - size);
            System.arraycopy(frame, offset, samples, size, copied);
            size += copied;
            offset += copied;
            quiet = voiced ? 0 : quiet + copied;
            if (size == MAX || (speechStart >= 0 && quiet >= PAUSE)) flush(false);
        }
    }

    void finish() {
        flush(true);
    }

    private void flush(boolean finished) {
        if (speechStart >= 0) {
            int start = Math.max(0, speechStart - PREROLL);
            int end = size - Math.max(0, quiet - PREROLL);
            // Keep short interjections when the surrounding audio makes a valid clip.
            end = Math.min(size, Math.max(end, start + MIN));
            if (end - start >= MIN) output.accept(Arrays.copyOfRange(samples, start, end));
        }
        int keep = finished || quiet == 0 ? 0 : Math.min(quiet, PREROLL);
        System.arraycopy(samples, size - keep, samples, 0, keep);
        size = keep;
        quiet = keep;
        speechStart = -1;
    }
}
