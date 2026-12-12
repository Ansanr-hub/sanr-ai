package com.ansanr.ai;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * GTE-small-zh 蒸馏学生模型：稀疏中文特征 → 线性投影 → 意图原型余弦。
 * 权重由 build/train/rebuild_student.py 生成，原型顺序与 Java TrainingData.INTENTS 对齐。
 */
public final class NeuralModel {

    private static final int HASH = 8192;
    private static final int DIM = 256;
    private static final String RESOURCE = "/sanr-neural.bin";

    private static final float[] COEF_FLAT = new float[HASH * DIM];
    private static final float[][] COEF = new float[DIM][HASH];
    private static final float[] INTERCEPT = new float[DIM];
    private static final float[] CENTROID_FLAT = new float[TrainingData.INTENTS.length * DIM];
    private static final float[][] CENTROID = new float[TrainingData.INTENTS.length][DIM];
    private static volatile boolean loaded = false;
    private static final Map<String, Prediction> NEURAL_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<String, Prediction>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Prediction> eldest) {
                    return size() > 2000;
                }
            });

    static {
        try (InputStream in = NeuralModel.class.getResourceAsStream(RESOURCE)) {
            if (in != null) {
                DataInputStream d = new DataInputStream(in);
                byte[] head = new byte[12];
                d.readFully(head);
                ByteBuffer hb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
                int h = hb.getInt(), dim = hb.getInt(), n = hb.getInt();
                if (h == HASH && dim == DIM && n == TrainingData.INTENTS.length) {
                    readFloats(d, COEF_FLAT);
                    for (int i = 0; i < DIM; i++) {
                        COEF[i] = Arrays.copyOfRange(COEF_FLAT, i * HASH, (i + 1) * HASH);
                    }
                    readFloats(d, INTERCEPT);
                    readFloats(d, CENTROID_FLAT);
                    for (int i = 0; i < n; i++) {
                        CENTROID[i] = Arrays.copyOfRange(CENTROID_FLAT, i * DIM, (i + 1) * DIM);
                    }
                    loaded = true;
                }
            }
        } catch (IOException ignored) {
            loaded = false;
        }
    }

    private static void readFloats(DataInputStream in, float[] out) throws IOException {
        byte[] buf = new byte[out.length * 4];
        in.readFully(buf);
        ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(out);
    }

    public static boolean available() {
        return loaded;
    }

    private static List<String> tokens(String question) {
        String s = question == null ? "" : question.toLowerCase(Locale.ROOT)
                .replaceAll("[\\s?？!！。，,、~～：:;；\"'`]+", "");
        List<Character> cjk = new ArrayList<>();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u4e00' && c <= '\u9fff') {
                cjk.add(c);
            }
        }
        List<String> out = new ArrayList<>();
        for (char c : cjk) {
            out.add(String.valueOf(c));
        }
        for (int i = 0; i + 1 < cjk.size(); i++) {
            out.add("" + cjk.get(i) + cjk.get(i + 1));
        }
        for (int i = 0; i + 2 < cjk.size(); i++) {
            out.add("" + cjk.get(i) + cjk.get(i + 1) + cjk.get(i + 2));
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[a-z0-9]+").matcher(s);
        while (m.find()) {
            out.add(m.group());
        }
        return out.size() > 120 ? new ArrayList<>(out.subList(0, 120)) : out;
    }

    private static Map<Integer, Float> sparse(String question) {
        Map<Integer, Float> out = new HashMap<>();
        List<String> toks = tokens(question);
        if (toks.isEmpty()) {
            return out;
        }
        float inv = (float) (1.0 / Math.sqrt(toks.size()));
        for (String t : toks) {
            int b = Math.floorMod(t.hashCode(), HASH);
            out.merge(b, (b % 2 == 0 ? 1f : -1f) * inv, Float::sum);
        }
        return out;
    }

    private static float[] embed(String question) {
        Map<Integer, Float> q = sparse(question);
        float[] emb = INTERCEPT.clone();
        for (Map.Entry<Integer, Float> e : q.entrySet()) {
            int b = e.getKey();
            float v = e.getValue();
            for (int k = 0; k < DIM; k++) {
                emb[k] += COEF[k][b] * v;
            }
        }
        float norm = 0;
        for (float v : emb) {
            norm += v * v;
        }
        norm = (float) Math.sqrt(norm);
        if (norm > 1e-6f) {
            for (int k = 0; k < DIM; k++) {
                emb[k] /= norm;
            }
        }
        return emb;
    }

    public static Prediction predict(String question) {
        if (!loaded) {
            return null;
        }
        if (question == null) {
            return null;
        }
        Prediction hit = NEURAL_CACHE.get(question);
        if (hit != null) {
            return hit;
        }
        float[] emb = embed(question);
        int best = -1;
        float bestDot = -2;
        for (int i = 0; i < CENTROID.length; i++) {
            float[] row = CENTROID[i];
            float dot = 0;
            for (int k = 0; k < DIM; k++) {
                dot += emb[k] * row[k];
            }
            if (dot > bestDot) {
                bestDot = dot;
                best = i;
            }
        }
        if (best < 0) {
            return null;
        }
        Prediction result = new Prediction(TrainingData.INTENTS[best].id(),
                Math.max(0, Math.min(1, (bestDot + 1f) / 2f)));
        NEURAL_CACHE.put(question, result);
        return result;
    }

    public record Prediction(String intentId, double score) {
    }

    private NeuralModel() {
    }
}
