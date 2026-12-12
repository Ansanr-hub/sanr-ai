package com.ansanr.ai;

import java.util.HashMap;
import java.util.Map;

/**
 * 真·学习模型：感知机，在训练问法上学习 token→意图 的权重。
 * 权重稀疏存储：每个词只记录它真正更新过的意图，1 万意图也不会爆内存。
 * 旧 TF-IDF/NB 只作辅助，不单独决定答案。
 */
public final class LearnedModel {

    private static final int N = TrainingData.INTENTS.length;
    private static final int EPOCHS = 2;

    /** 训练期稀疏权重：token → (意图下标 → 权重)。 */
    private static final Map<String, Map<Integer, Float>> W = new HashMap<>();
    /** 每轮快照累加，训练完取平均，降低过拟合。 */
    private static final Map<String, Map<Integer, Float>> ACC = new HashMap<>();

    /** 训练完成后的紧凑稀疏向量。 */
    private static final Map<String, Vec> SPARSE = new HashMap<>();
    /** 只在 DF 不超过该值的词上学权重；高频虚词没有区分度，还会拖慢训练。 */
    private static final int MAX_DF = 64;
    private static final java.util.Set<String> KEEP = new java.util.HashSet<>();
    /** 训练阶段 W 还没转成 SPARSE，scores 要读 W。 */
    private static boolean training = true;
    /** 训练用可复用打分缓冲，避免每条样本都分配 1 万长度数组。 */
    private static final float[] SCRATCH = new float[N];
    private static final int[] TOUCHED = new int[N];
    private static final int[] TOUCH_MARK = new int[N];
    private static int touchedCount;
    private static int touchStamp;

    private record Vec(int[] ids, float[] values) {
    }

    static {
        if (!loadModel()) {
            train();
        }
    }

    public static void exportModel(String path) throws Exception {
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(
                new java.io.FileOutputStream(path))) {
            out.writeInt(0x4c45524e); // LERN
            ModelIO.strSet(out, KEEP);
            out.writeInt(SPARSE.size());
            for (Map.Entry<String, Vec> e : SPARSE.entrySet()) {
                ModelIO.str(out, e.getKey());
                out.writeInt(e.getValue().ids.length);
                for (int id : e.getValue().ids) {
                    out.writeInt(id);
                }
                for (float v : e.getValue().values) {
                    out.writeFloat(v);
                }
            }
        }
    }

    private static boolean loadModel() {
        try (java.io.DataInputStream in = new java.io.DataInputStream(
                java.util.Objects.requireNonNull(ModelIO.open("learned-model.bin")))) {
            if (in.readInt() != 0x4c45524e) {
                return false;
            }
            KEEP.addAll(ModelIO.strSet(in));
            int n = in.readInt();
            SPARSE.clear();
            for (int i = 0; i < n; i++) {
                String t = ModelIO.str(in);
                int len = in.readInt();
                int[] ids = new int[len];
                float[] vals = new float[len];
                for (int j = 0; j < len; j++) {
                    ids[j] = in.readInt();
                }
                for (int j = 0; j < len; j++) {
                    vals[j] = in.readFloat();
                }
                SPARSE.put(t, new Vec(ids, vals));
            }
            training = false;
            return true;
        } catch (Exception e) {
            SPARSE.clear();
            KEEP.clear();
            return false;
        }
    }

    private static void train() {
        long _t = System.nanoTime();
        training = true;
        // 先统计文档频率，丢掉到处都出现的虚词（它们没有区分度且训练极慢）。
        java.util.Map<String, Integer> df = new HashMap<>();
        for (int i = 0; i < N; i++) {
            for (String q : TrainingData.INTENTS[i].questions()) {
                java.util.Set<String> uniq = new java.util.HashSet<>();
                for (String t : AiModel.tokensWithTrigram(q)) {
                    uniq.add(t);
                }
                for (String t : uniq) {
                    df.merge(t, 1, Integer::sum);
                }
            }
        }
        for (java.util.Map.Entry<String, Integer> e : df.entrySet()) {
            if (e.getValue() <= MAX_DF) {
                KEEP.add(e.getKey());
            }
        }
        df.clear();
        // 不缓存全部训练分词：1 万意图时那会占几百 MB，直接逐轮重算。
        for (int epoch = 0; epoch < EPOCHS; epoch++) {
            for (int i = 0; i < N; i++) {
                for (String q : TrainingData.INTENTS[i].questions()) {
                    String[] tokens = AiModel.tokensWithTrigram(q);
                    if (tokens.length == 0) {
                        continue;
                    }
                    int guess = argmaxTrain(tokens);
                    if (guess == i) {
                        continue;
                    }
                    for (String t : tokens) {
                        if (!KEEP.contains(t)) {
                            continue;
                        }
                        Map<Integer, Float> w = W.computeIfAbsent(t, k -> new HashMap<>());
                        w.merge(i, 1f, Float::sum);
                        w.merge(guess, -1f, Float::sum);
                    }
                }
            }
            for (Map.Entry<String, Map<Integer, Float>> e : W.entrySet()) {
                Map<Integer, Float> acc = ACC.computeIfAbsent(e.getKey(), k -> new HashMap<>());
                for (Map.Entry<Integer, Float> v : e.getValue().entrySet()) {
                    acc.merge(v.getKey(), v.getValue(), Float::sum);
                }
            }
        }
        for (Map.Entry<String, Map<Integer, Float>> e : ACC.entrySet()) {
            Map<Integer, Float> m = e.getValue();
            int[] ids = new int[m.size()];
            float[] vals = new float[m.size()];
            int k = 0;
            for (Map.Entry<Integer, Float> v : m.entrySet()) {
                ids[k] = v.getKey();
                vals[k] = v.getValue() / EPOCHS;
                k++;
            }
            SPARSE.put(e.getKey(), new Vec(ids, vals));
        }
        W.clear();
        ACC.clear();
        training = false;
    }

    /** 训练专用：只扫描被更新的意图，复用缓冲，避免 O(样本数×意图数) 分配。 */
    private static int argmaxTrain(String[] tokens) {
        touchedCount = 0;
        touchStamp++;
        for (String t : tokens) {
            if (!KEEP.contains(t)) {
                continue;
            }
            Map<Integer, Float> w = W.get(t);
            if (w == null) {
                continue;
            }
            for (Map.Entry<Integer, Float> e : w.entrySet()) {
                int id = e.getKey();
                if (TOUCH_MARK[id] != touchStamp) {
                    TOUCH_MARK[id] = touchStamp;
                    TOUCHED[touchedCount++] = id;
                }
                SCRATCH[id] += e.getValue();
            }
        }
        int best = 0;
        float bestVal = 0f;
        for (int i = 0; i < touchedCount; i++) {
            int id = TOUCHED[i];
            if (SCRATCH[id] > bestVal) {
                bestVal = SCRATCH[id];
                best = id;
            }
            SCRATCH[id] = 0f;
        }
        return best;
    }

    private static int argmax(String[] tokens) {
        float[] score = scores(tokens);
        int best = 0;
        for (int i = 1; i < N; i++) {
            if (score[i] > score[best]) {
                best = i;
            }
        }
        return best;
    }

    /** 每个意图的线性得分；只累加该词真正学过的意图。 */
    public static float[] scores(String[] tokens) {
        float[] out = new float[N];
        for (String t : tokens) {
            if (training) {
                Map<Integer, Float> w = W.get(t);
                if (w != null) {
                    for (Map.Entry<Integer, Float> e : w.entrySet()) {
                        out[e.getKey()] += e.getValue();
                    }
                }
            } else {
                Vec v = SPARSE.get(t);
                if (v == null) {
                    continue;
                }
                int[] ids = v.ids();
                float[] vals = v.values();
                for (int i = 0; i < ids.length; i++) {
                    out[ids[i]] += vals[i];
                }
            }
        }
        return out;
    }

    /** 归一到 [0,1]，便于和 TF-IDF 余弦融合。 */
    public static double[] normalized(String[] tokens) {
        java.util.LinkedHashSet<String> uniq = new java.util.LinkedHashSet<>();
        for (String t : tokens) {
            uniq.add(t);
            if (uniq.size() >= 80) {
                break;
            }
        }
        float[] raw = scores(uniq.toArray(new String[0]));
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (float v : raw) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        double[] out = new double[N];
        double range = max - min;
        if (range < 1e-9) {
            return out;
        }
        for (int i = 0; i < N; i++) {
            out[i] = (raw[i] - min) / range;
        }
        return out;
    }

    public static int vocabularySize() {
        return SPARSE.size();
    }

    private LearnedModel() {
    }
}
