package org.localvoice.keyboard;

import ai.onnxruntime.*;
import android.content.Context;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Iterator;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

final class CompactEngine implements AutoCloseable {
    static final int RATE = 16000;
    private static final String GRAPH = "freococo-ctc-int8-v1.onnx";
    private static final long GRAPH_BYTES = 31348046;
    private static final String ASSETS = "myanmar_asr/";
    private final OrtEnvironment environment = OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final String[] tokens;
    private final String inputName;

    CompactEngine(Context context) throws Exception {
        tokens = readVocabulary(context);
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(1);
            options.setInterOpNumThreads(1);
            options.setMemoryPatternOptimization(false);
            options.setCPUArenaAllocator(false);
            session = environment.createSession(extractGraph(context).getPath(), options);
        }
        inputName = session.getInputNames().iterator().next();
    }

    String transcribe(short[] samples, int length, BooleanSupplier cancelled) throws Exception {
        if (length < RATE / 2) return "";
        if (cancelled.getAsBoolean()) throw new InterruptedException();
        float[] waveform = new float[length];
        for (int i = 0; i < length; i++) waveform[i] = samples[i] / 32768f;
        try (OnnxTensor input = OnnxTensor.createTensor(environment, FloatBuffer.wrap(waveform), new long[]{1, length});
             OrtSession.Result output = session.run(Collections.singletonMap(inputName, input))) {
            if (cancelled.getAsBoolean()) throw new InterruptedException();
            return decode(((OnnxTensor) output.get(0)).getLongBuffer(), tokens);
        }
    }

    static String decode(LongBuffer ids, String[] tokens) throws IOException {
        if (ids == null) throw new IOException("Expected CTC token IDs");
        StringBuilder text = new StringBuilder();
        long last = 0;
        while (ids.hasRemaining()) {
            long id = ids.get();
            if (id != 0 && id != 1 && id != last) {
                if (id < 0 || id >= tokens.length || tokens[(int) id] == null) {
                    throw new IOException("Unexpected Myanmar ASR token ID");
                }
                text.append(tokens[(int) id]);
            }
            last = id;
        }
        return text.toString();
    }
    private static synchronized File extractGraph(Context context) throws IOException {
        File model = new File(context.getNoBackupFilesDir(), GRAPH);
        if (model.length() == GRAPH_BYTES) return model;
        File partial = new File(model.getParentFile(), GRAPH + ".part");
        try {
            try (InputStream in = context.getAssets().open(ASSETS + GRAPH);
                 FileOutputStream out = new FileOutputStream(partial)) {
                byte[] bytes = new byte[65536];
                int count;
                while ((count = in.read(bytes)) != -1) out.write(bytes, 0, count);
                out.getFD().sync();
            }
            if (partial.length() != GRAPH_BYTES || !partial.renameTo(model)) {
                throw new IOException("Could not store Myanmar ASR model");
            }
            return model;
        } finally {
            if (partial.isFile()) partial.delete();
        }
    }

    private static String[] readVocabulary(Context context) throws Exception {
        JSONObject vocabulary;
        try (InputStream in = context.getAssets().open(ASSETS + "vocab.json");
             ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            byte[] bytes = new byte[4096];
            int count;
            while ((count = in.read(bytes)) != -1) data.write(bytes, 0, count);
            vocabulary = new JSONObject(new String(data.toByteArray(), StandardCharsets.UTF_8));
        }
        String[] tokens = new String[vocabulary.length()];
        for (Iterator<String> keys = vocabulary.keys(); keys.hasNext();) {
            String token = keys.next();
            tokens[vocabulary.getInt(token)] = token;
        }
        return tokens;
    }

    @Override public void close() throws OrtException { session.close(); }
}
