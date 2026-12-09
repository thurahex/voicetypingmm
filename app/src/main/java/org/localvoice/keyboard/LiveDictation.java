package org.localvoice.keyboard;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class LiveDictation {
    private static final int LIMIT = 60 * CompactEngine.RATE;
    private static final long IDLE_MS = 8000;

    interface Listener {
        void processing();
        void phrase(String text);
        void finished(String error);
    }

    private final Context context;
    private final ExecutorService microphone = Executors.newSingleThreadExecutor();
    private final ExecutorService inference = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable unloadIdle = () -> inference.execute(this::closeEngine);
    private CompactEngine engine;
    private boolean closed;

    LiveDictation(Context context) {
        this.context = context.getApplicationContext();
    }

    Session start(Listener listener) {
        main.removeCallbacks(unloadIdle);
        Session session = new Session(listener);
        inference.execute(() -> {
            if (session.cancelled) return;
            try {
                if (engine == null) engine = new CompactEngine(context);
            } catch (Exception | LinkageError | OutOfMemoryError failure) {
                fail(session, failure, "Could not load the offline engine");
            }
        });
        microphone.execute(() -> record(session));
        return session;
    }

    void releaseWhenIdle() {
        if (closed) return;
        main.removeCallbacks(unloadIdle);
        main.postDelayed(unloadIdle, IDLE_MS);
    }

    void close() {
        closed = true;
        main.removeCallbacks(unloadIdle);
        // Drain the recorder first so it can safely submit its final inference task.
        microphone.execute(() -> {
            inference.execute(this::closeEngine);
            inference.shutdown();
        });
        microphone.shutdown();
    }

    private void record(Session session) {
        if (session.cancelled) return;
        AudioRecord audio = null;
        String error = null;
        PhraseBuffer phrases = new PhraseBuffer(samples -> inference.execute(() -> decode(session, samples)));
        try {
            int rate = CompactEngine.RATE;
            int buffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (buffer <= 0) throw new IllegalStateException("16 kHz microphone capture is unavailable");
            audio = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(buffer, 6400));
            if (audio.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("Microphone unavailable");
            if (session.cancelled || session.stop) return;
            audio.startRecording();
            if (audio.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new IllegalStateException("Could not start microphone");
            }
            short[] frame = new short[640];
            int recorded = 0;
            while (!session.cancelled && !session.stop && recorded < LIMIT) {
                int count = audio.read(frame, 0, Math.min(frame.length, LIMIT - recorded));
                if (count <= 0) throw new IllegalStateException("Microphone read failed");
                phrases.append(frame, count);
                recorded += count;
            }
        } catch (Exception failure) {
            Log.w("LocalVoiceKeyboard", "Microphone capture failed", failure);
            error = "Microphone unavailable";
        } finally {
            if (audio != null) audio.release();
            if (!session.cancelled) {
                deliver(session, session.listener::processing);
                phrases.finish();
                String result = error;
                inference.execute(() -> deliver(session, () -> session.listener.finished(result)));
            }
        }
    }

    private void decode(Session session, short[] samples) {
        if (session.cancelled || engine == null) return;
        try {
            String text = engine.transcribe(samples, samples.length, () -> session.cancelled);
            if (!text.isEmpty()) deliver(session, () -> session.listener.phrase(text));
        } catch (InterruptedException cancelled) {
            // Discarded recordings may still have phrases waiting in the queue.
        } catch (Exception | LinkageError | OutOfMemoryError failure) {
            fail(session, failure, "Dictation stopped. Try again.");
        }
    }

    private void fail(Session session, Throwable failure, String message) {
        closeEngine();
        Log.w("LocalVoiceKeyboard", "Offline inference failed", failure);
        if (!session.cancelled) {
            session.cancelled = true;
            main.post(() -> session.listener.finished(message));
        }
    }

    private void deliver(Session session, Runnable callback) {
        if (!session.cancelled) main.post(() -> {
            if (!session.cancelled) callback.run();
        });
    }

    private void closeEngine() {
        if (engine == null) return;
        try { engine.close(); } catch (Exception ignored) { }
        engine = null;
    }

    static final class Session {
        private final Listener listener;
        private volatile boolean cancelled;
        private volatile boolean stop;

        private Session(Listener listener) { this.listener = listener; }
        void stop() { stop = true; }
        void cancel() { cancelled = true; }
    }
}
