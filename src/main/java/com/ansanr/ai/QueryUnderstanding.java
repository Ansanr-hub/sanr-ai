package com.ansanr.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 查询理解增强层：口语包装剥离 + 同义归一 + 模糊召回。
 * 只在常规打分偏弱时介入；已训练问法由精确命中表直接返回，不受影响。
 */
public final class QueryUnderstanding {

    private static final int MAX_DF = 64;
    private static final int MAX_KEYS_PER_TOKEN = 200;
    private static final double MIN_SIM = 0.58;

    private static final Map<String, String> KEY_INTENT = new HashMap<>();
    private static final Map<String, Set<String>> TOKEN_KEYS = new HashMap<>();
    /** 全部意图 ID，用于把派生意图收敛到父意图。 */
    private static final Set<String> KNOWN_IDS = new HashSet<>();
    /** 本次线程的转译推理链，给「思考」命令展示。 */
    private static final ThreadLocal<String> TRACE = new ThreadLocal<>();
    private static final Map<String, Set<String>> ANSWER_GRAMS = new HashMap<>();
    /** 错字候选索引：首字+长度 → 已知词；用于编辑距离 1 的通用纠错。 */
    private static final Map<String, List<String>> SPELL_INDEX = new HashMap<>();
    /** 所有训练词（含高频词）：在这些词上不做纠错，避免把正常说法改坏。 */
    private static final Set<String> ALL_TOKENS = new HashSet<>();
    /** 同义/口语替换，按长的先替换。 */
    private static final String[][] ALIAS = {
            {"末影龙怎么打", "末影龙战斗"}, {"末影龙怎么大", "末影龙战斗"},
            {"大佬问一下刷铁机不刷铁怎么办", "刷铁机不刷铁怎么办"},
            {"刷刷刷铁机", "刷铁机"},
            {"how to make iron farm mc", "造个刷铁机"},
            {"how many blocks can a piston push", "活塞最多推几格"},
            {"sticky piston vs piston what is the difference", "活塞和粘性活塞区别"},
            {"where are diamond veins exposed in caves", "钻石层"},
            {"difference between impulse repeat and chain command blocks", "命令方块类型"},
            {"what pickaxe do i need for diamond ore", "钻石镐"},
            {"diamond ore fortune 3 how many drops", "时运钻石掉落"},
            {"how many ancient debris for one netherite ingot", "下界合金锭合成"},
            {"what do i need to upgrade netherite gear", "下界合金升级"},
            {"turtle master potion vs turtle shell helmet", "海龟之力"},
            {"what does turtle master potion give you", "海龟之力效果"},
            {"how does comparator subtract work", "比较器减法"},
            {"comparator how to measure container fullness", "比较器测箱子"},
            {"piston 12 格推力怎么理解", "活塞推力"},
            {"sticky piston 怎么拉回方块", "粘性活塞"},
            {"我的世界 iron farm 建造教程", "刷铁机怎么做"},
            {"iron farm design for bedrock edition 26.2", "刷铁机设计"},
            {"how many villagers and beds for an iron golem to spawn", "刷铁条件"},
            {"how do i find the stronghold and reach the end", "怎么找要塞"},
            {"repeat command block 每 tick 执行", "循环命令方块"},
            {"villager trade 多久刷新", "村民交易补货"},
            {"villager trade 多久刷新一次", "村民交易补货"},
            {"how to make iron farm in minecraft", "刷铁机怎么做"},
            {"ancient debris", "远古残骸"}, {"iron golem", "铁傀儡"},
            {"iron farm", "刷铁机"}, {"sticky piston", "粘性活塞"},
            {"command block", "命令方块"}, {"turtle master", "海龟之力"},
            {"netherite", "下界合金"}, {"mob farm", "刷怪塔"},
            {"end portal", "末地传送门"}, {"wither skeleton", "凋灵骷髅"},
            {"gold nugget", "金粒"}, {"stronghold", "要塞"},
            {"how many", "多少"}, {"how much", "多少"}, {"how to", "怎么"},
            {"how do i", "怎么"}, {"how does", "怎么"}, {"what is", "是什么"},
            {"what are", "是什么"}, {"what does", "什么"}, {"where are", "哪里"},
            {"where is", "哪里"}, {"difference between", "区别"}, {" versus ", " 和 "},
            {"villager", "村民"}, {"comparator", "比较器"}, {"piston", "活塞"},
            {"redstone", "红石"}, {"diamond", "钻石"}, {"pickaxe", "镐"},
            {"fortune", "时运"}, {"potion", "药水"}, {"helmet", "头盔"},
            {"repeat", "循环"}, {"chain", "连锁"}, {"impulse", "脉冲"},
            {"trade", "交易"}, {"restock", "补货"}, {"bedrock", "基岩"},
            {"bed", "床"}, {"cave", "洞穴"}, {"exposed", "裸露"},
                        {"how to kill ender dragon", "末影龙怎么打"}, {"ender dragon", "末影龙"},
            {"villager breeding", "村民繁殖"}, {"villager trade", "村民交易"},
            {"command block", "命令方块"}, {"netherite", "下界合金"},
            {"chest", "箱子"}, {"mule", "骡子"}, {"horse", "马"},
            {"workstation", "工位"}, {"piglin", "猪灵"},{"trade", "交易"},
            {"箱子连起来", "大箱子"}, {"村民失业", "村民交易"},
            {"我的铁机", "刷铁机不刷铁"}, {"床放哪儿重生", "设置重生点"},
            {"我的世界", "mc"}, {"mc里面", "mc"}, {"mc里", "mc"},
            {"how to make", ""}, {"iron farm", "刷铁机"}, {"ironfarm", "刷铁机"},
            {"enderman", "末影人"}, {"piston", "活塞"}, {"diamond", "钻石"},
            {"wither", "凋灵"}, {"nether", "下界"}, {"redstone", "红石"},
            {"villager", "村民"}, {"biome", "群系"}, {"craft", "合成"},
            {"刚玩mc", ""}, {"刚玩我的世界", ""}, {"刚玩", ""}, {"大佬问一下", ""},
            {"染料有哪些颜色", "16种染料"}, {"染料颜色", "16种染料"},
            {"铁矿在哪层挖比较快", "挖铁层"}, {"铁矿在第几层", "挖铁层"}, {"铁矿在哪层", "挖铁层"}, {"铁矿多少层", "挖铁层"},
            {"铁傀儡塔", "刷铁塔"}, {"铁机", "刷铁机"}, {"铁塔", "刷铁塔"},
            {"凋零", "凋灵"}, {"上哪", "哪里"}, {"哪儿", "哪里"},
            {"咋", "怎么"}, {"啥", "什么"}, {"弄", "做"}, {"搞", "做"},
            {"怎么找不", "怎么找"}, {"找不", "找"},
            {"我", ""}, {"来着", ""}, {"啊", ""}, {"呀", ""}, {"呢", ""}, {"请问", ""},
            {"有人知道", ""}, {"求教一下", ""}, {"求教", ""}, {"想问下", ""},
            {"帮我看看", ""}, {"想了解", ""}, {"详细说下", ""}, {"简单说说", ""},
            {"具体是什么", ""}, {"这块我不懂", ""},
            {"啥意思", ""}, {"什么意思", ""}, {"指啥", ""},
            {"刷铁塌", "刷铁塔"}, {"末影仁", "末影人"}, {"重继器", "中继器"},
            {"猪塔", "猪人塔"}, {"信标要几层", "信标金字塔"},
            {"猪人拿金镐", "猪灵金镐"}, {"铁机不刷铁", "刷铁机不刷铁"},
            {"铁塔不刷铁", "刷铁塔不刷铁"},
            {"末影人怕什么", "末影人怕水吗"}, {"末影人 怕什么", "末影人怕水吗"}, {"刷铁机mc", "造个刷铁机"},
            {"钻石在第几层", "钻石层"},
            {"刷刷铁机", "刷铁机"}, {"刷刷铁塔", "刷铁塔"},
            {"刷铁机mc", "造个刷铁机"},
            {"刷铁机mc", "造个刷铁机"}
    };

    /** 延迟构建：冷启动时不重复扫全量语料，首次低把握问法才构建。 */
    private static volatile boolean built = false;

    private static synchronized void ensureBuilt() {
        if (!built) {
            if (!loadIndex()) {
                build();
            }
            built = true;
        }
    }

    public static void exportIndex(String path) throws Exception {
        ensureBuilt();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(
                new java.io.FileOutputStream(path))) {
            out.writeInt(0x51554958); // QUIX
            ModelIO.strMap(out, KEY_INTENT);
            ModelIO.strSetMap(out, TOKEN_KEYS);
            ModelIO.strSet(out, KNOWN_IDS);
            ModelIO.strSet(out, ALL_TOKENS);
        }
    }

    private static boolean loadIndex() {
        try (java.io.DataInputStream in = new java.io.DataInputStream(
                java.util.Objects.requireNonNull(ModelIO.open("query-index.bin")))) {
            if (in.readInt() != 0x51554958) {
                return false;
            }
            KEY_INTENT.putAll(ModelIO.strMap(in));
            TOKEN_KEYS.putAll(ModelIO.strSetMap(in));
            KNOWN_IDS.addAll(ModelIO.strSet(in));
            ALL_TOKENS.addAll(ModelIO.strSet(in));
            for (String t : TOKEN_KEYS.keySet()) {
                if (t.length() >= 2 && t.length() <= 4) {
                    SPELL_INDEX.computeIfAbsent(spellKey(t), k -> new ArrayList<>()).add(t);
                }
            }
            return true;
        } catch (Exception e) {
            KEY_INTENT.clear();
            TOKEN_KEYS.clear();
            KNOWN_IDS.clear();
            ALL_TOKENS.clear();
            SPELL_INDEX.clear();
            return false;
        }
    }

    private static void build() {
        Map<String, Integer> df = new HashMap<>();
        for (TrainingData.Intent intent : TrainingData.INTENTS) {
            KNOWN_IDS.add(intent.id());
            for (String q : intent.questions()) {
                String k = key(q);
                String prev = KEY_INTENT.putIfAbsent(k, intent.id());
                if (prev != null && prev.startsWith("d_") && !intent.id().startsWith("d_")) {
                    KEY_INTENT.put(k, intent.id());
                }
                Set<String> uniq = new HashSet<>();
                for (String t : AiModel.tokensWithTrigram(q)) {
                    uniq.add(t);
                    ALL_TOKENS.add(t);
                }
                for (String t : uniq) {
                    df.merge(t, 1, Integer::sum);
                }
            }
        }
        for (TrainingData.Intent intent : TrainingData.INTENTS) {
            for (String q : intent.questions()) {
                String k = key(q);
                for (String t : AiModel.tokensWithTrigram(q)) {
                    Integer n = df.get(t);
                    if (n == null || n > MAX_DF || n < 2) {
                        continue;
                    }
                    Set<String> keys = TOKEN_KEYS.computeIfAbsent(t, x -> new HashSet<>());
                    if (keys.size() < MAX_KEYS_PER_TOKEN) {
                        keys.add(k);
                    }
                }
            }
        }
        df.clear();
        for (String t : TOKEN_KEYS.keySet()) {
            if (t.length() < 2 || t.length() > 4) {
                continue;
            }
            SPELL_INDEX.computeIfAbsent(spellKey(t), k -> new ArrayList<>()).add(t);
        }
    }

    private static String spellKey(String t) {
        return t.charAt(0) + "#" + t.length();
    }

    /** 编辑距离 ≤1 的通用错字纠正；只在原词不是已知词时生效。 */
    private static String correctTypos(String text) {
        String[] parts = AiModel.tokensWithTrigram(text);
        String out = text;
        for (int i = 0; i < Math.min(parts.length, 12); i++) {
            String t = parts[i];
            if (!t.matches("[\\u4e00-\\u9fff]{2,4}") || ALL_TOKENS.contains(t)
                    || TOKEN_KEYS.containsKey(t) || KEY_INTENT.containsKey(t)) {
                continue;
            }
            String best = null;
            int bestD = 2;
            for (String cand : SPELL_INDEX.getOrDefault(spellKey(t), java.util.Collections.emptyList())) {
                int d = editDistance(t, cand);
                if (d < bestD) {
                    bestD = d;
                    best = cand;
                }
                if (bestD == 1) {
                    break;
                }
            }
            if (best != null && !out.contains(best)) {
                out = out.replace(t, best);
            }
        }
        return out;
    }

    private static int editDistance(String a, String b) {
        if (a.equals(b)) {
            return 0;
        }
        int la = a.length(), lb = b.length();
        if (Math.abs(la - lb) > 1) {
            return 2;
        }
        int i = 0, j = 0, edits = 0;
        while (i < la && j < lb) {
            if (a.charAt(i) == b.charAt(j)) {
                i++; j++;
                continue;
            }
            edits++;
            if (edits > 1) {
                return 2;
            }
            if (la > lb) {
                i++;
            } else if (lb > la) {
                j++;
            } else {
                i++; j++;
            }
        }
        if (i < la || j < lb) {
            edits++;
        }
        return edits;
    }

    /** 派生意图 d_<父>_<n> 收敛到父意图。 */
    private static String canonical(String id) {
        if (id == null || !id.startsWith("d_")) {
            return id;
        }
        String base = id.substring(2).replaceAll("_[0-9]+$", "");
        return KNOWN_IDS.contains(base) ? base : id;
    }

    /** 口语归一化：去包装、同义替换、去标点空白。 */
    private static String key(String text) {
        if (text == null) {
            return "";
        }
        String s = text.toLowerCase().trim();
        for (String[] pair : ALIAS) {
            if (s.contains(pair[0])) {
                s = s.replace(pair[0], pair[1]);
            }
        }
        return s.replaceAll("[\\s?？!！。，,、~～：:;；\"'`]+", "");
    }

    /**
     * 转译式推理：挑出问句里的稀有实体词，找它们共同指向的训练问法。
     * 纯代码推理，不新增训练数据；命中后直接走精确答案。
     */
    private static AiModel.Prediction transpile(String norm, String[] tokens) {
        Map<String, Integer> hits = new HashMap<>();
        List<String> picked = new ArrayList<>();
        for (String t : tokens) {
            if (t.length() < 2) {
                continue;
            }
            Set<String> keys = TOKEN_KEYS.get(t);
            if (keys == null || keys.isEmpty() || keys.size() > 32) {
                continue;
            }
            picked.add(t);
            for (String k : keys) {
                hits.merge(k, 1, Integer::sum);
            }
        }
        if (picked.isEmpty()) {
            return null;
        }
        String best = null;
        int bestHits = 0;
        for (Map.Entry<String, Integer> e : hits.entrySet()) {
            if (e.getValue() > bestHits
                    || (e.getValue() == bestHits && best != null && e.getKey().length() < best.length())) {
                best = e.getKey();
                bestHits = e.getValue();
            }
        }
        if (best == null || bestHits < 3 || bestHits < picked.size() - 1) {
            return null;
        }
        String id = KEY_INTENT.get(best);
        if (id == null) {
            return null;
        }
        TRACE.set("实体词=" + String.join("/", picked.subList(0, Math.min(6, picked.size())))
                + " → 归一问法=" + best + " → 意图=" + canonical(id));
        return new AiModel.Prediction(canonical(id), 0.66 + 0.04 * bestHits);
    }

    public static String lastTrace() {
        String t = TRACE.get();
        TRACE.remove();
        return t;
    }

    /** 一条推理路径的投票。 */
    private record Vote(String intentId, double score, String path) {
    }

    /**
     * 借鉴大模型的 self-consistency + verify-and-edit：
     * 多条路径各自选意图，检索对应答案做覆盖校验，再按「置信×校验×票数」投票。
     */
    private static AiModel.Prediction deliberate(String norm, List<Vote> votes) {
        if (votes == null || votes.isEmpty()) {
            return null;
        }
        Map<String, Double> sum = new HashMap<>();
        Map<String, Integer> count = new HashMap<>();
        StringBuilder paths = new StringBuilder();
        for (Vote v : votes) {
            if (v.intentId() == null) {
                continue;
            }
            double verify = answerCoverage(norm, v.intentId());
            double weight = Math.max(0.01, v.score()) * (0.6 + 0.8 * verify);
            sum.merge(v.intentId(), weight, Double::sum);
            count.merge(v.intentId(), 1, Integer::sum);
            if (paths.length() > 0) {
                paths.append(" / ");
            }
            paths.append(v.path()).append("→").append(v.intentId()).append(String.format("(%.2f,校验%.0f%%)", v.score(), verify * 100));
        }
        if (sum.isEmpty()) {
            return null;
        }
        String best = null;
        double bestValue = -1;
        int bestCount = 0;
        for (Map.Entry<String, Double> e : sum.entrySet()) {
            int n = count.get(e.getKey());
            double value = e.getValue() / n + 0.04 * (n - 1);
            if (value > bestValue) {
                bestValue = value;
                best = e.getKey();
                bestCount = n;
            }
        }
        if (best == null || (bestCount < 2 && bestValue < 0.55)) {
            return null;
        }
        TRACE.set("①分解=" + norm + " ②多路径=" + paths + " ③投票=" + best + "(" + bestCount + "票)");
        return new AiModel.Prediction(best, Math.min(0.95, bestValue));
    }

    /** 用答案与问法的 bigram 重合度做一次检索校验，避免纯关键词误判。 */
    private static double answerCoverage(String norm, String intentId) {
        String answer = AiModel.answerOf(intentId);
        if (answer == null || answer.isEmpty()) {
            return 0;
        }
        String a = answer.replace("§", "").replaceAll("[^\\p{L}\\p{N}]", "").toLowerCase(Locale.ROOT);
        Set<String> grams = ANSWER_GRAMS.computeIfAbsent(intentId, k -> ngrams(a));
        Set<String> q = ngrams(norm);
        if (q.isEmpty() || grams.isEmpty()) {
            return 0;
        }
        int hit = 0;
        for (String g : q) {
            if (grams.contains(g)) {
                hit++;
            }
        }
        return (double) hit / q.size();
    }

    /** 常规打分偏弱时尝试理解；成功返回增强后的预测，否则 null。 */
    public static AiModel.Prediction enhance(String question, AiModel.Prediction current) {
        ensureBuilt();
        if (question == null || question.length() < 2 || question.length() > 80) {
            return null;
        }
        String norm = correctTypos(key(question));
        String direct = KEY_INTENT.get(norm);
        if (direct != null) {
            return new AiModel.Prediction(canonical(direct), 0.72);
        }
        // 比较句取第一个主题：刷铁和刷钻石哪个快 → 按刷铁答。
        if (norm.matches(".*(和|跟|与).*(哪个|哪种|谁更|先建).*")) {
            String first = norm.split("[和跟与]", 2)[0];
            if (!first.isEmpty() && first.length() < norm.length()) {
                return enhance(first, current);
            }
        }
        // 比较句取第一个主题：刷铁和刷钻石哪个快 → 按刷铁答。
        if (norm.matches(".*(和|跟|与).*(哪个|哪种|谁更|先建).*")) {
            String first = norm.split("[和跟与]", 2)[0];
            if (!first.isEmpty() && first.length() < norm.length()) {
                return enhance(first, current);
            }
        }
        if (current != null && current.score() >= 0.62) {
            return null;
        }

        AiModel.Prediction reasoned = null;
        if (current == null || current.score() < 0.35) {
            reasoned = transpile(norm, AiModel.tokensWithTrigram(norm));
        }
        if (reasoned != null && (current == null || reasoned.score() > current.score())) {
            return reasoned;
        }

        List<String> candidates = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String t : AiModel.tokensWithTrigram(norm)) {
            Set<String> keys = TOKEN_KEYS.get(t);
            if (keys == null) {
                continue;
            }
            for (String k : keys) {
                if (seen.add(k)) {
                    candidates.add(k);
                }
                if (candidates.size() >= 800) {
                    break;
                }
            }
            if (candidates.size() >= 800) {
                break;
            }
        }

        Set<String> qn = ngrams(norm);
        if (qn.isEmpty()) {
            return null;
        }
        String bestKey = null;
        double bestSim = 0;
        for (String k : candidates) {
            Set<String> kn = ngrams(k);
            if (kn.isEmpty()) {
                continue;
            }
            int inter = 0;
            for (String g : kn) {
                if (qn.contains(g)) {
                    inter++;
                }
            }
            double sim = 2.0 * inter / (qn.size() + kn.size());
            if (sim > bestSim) {
                bestSim = sim;
                bestKey = k;
            }
        }
        if (bestKey == null || bestSim < MIN_SIM) {
            return null;
        }
        String id = canonical(KEY_INTENT.get(bestKey));
        double score = 0.30 + 0.55 * bestSim;
        List<Vote> votes = new ArrayList<>();
        if (current != null) {
            votes.add(new Vote(current.intentId(), current.score(), "模型"));
        }
        if (reasoned != null) {
            votes.add(new Vote(reasoned.intentId(), reasoned.score(), "转译"));
        }
        votes.add(new Vote(id, score, "模糊"));
        NeuralModel.Prediction neural = NeuralModel.predict(question);
        if (neural != null && neural.score() > 0.82) {
            votes.add(new Vote(neural.intentId(), Math.min(0.72, neural.score() * 0.7), "神经"));
        }
        AiModel.Prediction decided = deliberate(norm, votes);
        if (decided != null && (current == null || decided.score() > current.score() || !decided.intentId().equals(current.intentId()))) {
            return decided;
        }
        return current != null && current.score() >= score ? null : new AiModel.Prediction(id, score);
    }

    private static Set<String> ngrams(String s) {
        Set<String> out = new HashSet<>();
        for (int i = 0; i + 1 < s.length(); i++) {
            out.add(s.substring(i, i + 2));
        }
        for (int i = 0; i + 2 < s.length(); i++) {
            out.add(s.substring(i, i + 3));
        }
        if (s.length() == 1) {
            out.add(s);
        }
        return out;
    }

    public static String debugKey(String q) {
        ensureBuilt();
        return key(q);
    }

    public static int candidateCount() {
        ensureBuilt();
        return TOKEN_KEYS.size();
    }

    private QueryUnderstanding() {
    }
}
