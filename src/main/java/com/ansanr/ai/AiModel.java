package com.ansanr.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 离线轻量意图模型：朴素贝叶斯 + TF-IDF 余弦相似度融合。
 * 训练语料来自 {@link TrainingData}，加载时训练一次，推理纯本地、零联网、零依赖。
 *
 * 泛化原理：中文按「单字 + 相邻双字(bigram)」切分，英文/数字按连续串切分。
 * 于是「刷铁塔」与训练里的「刷铁机」共享 bigram「刷铁」，能命中同一意图——
 * 这是关键词精确匹配做不到的。
 */
public final class AiModel {

    public record Prediction(String intentId, double score) {
    }

    // 停用词：在所有意图里都常见，无区分度（TF-IDF 也会自动降权）
    private static final Set<String> STOP = Set.of(
            "怎么", "如何", "什么", "为什么", "为什", "可以", "能否", "请问", "一下",
            "的", "了", "吗", "啊", "呢", "吧", "我", "你", "要", "做", "个", "用",
            "在", "是", "有", "和", "不", "没", "被", "把", "给", "能", "会", "想",
            // 中文数字：单独出现时无实义，避免「一二三四五」被当算式
            "一", "二", "三", "四", "五", "六", "七", "八", "九", "十", "百", "千", "万", "零", "两",
            "今天", "明天", "昨天", "现在", "这个", "那个",
            "how", "to", "the", "a", "of", "what", "why", "my", "is", "do");

    /** 每个意图训练后的模型参数。 */
    private static final class Model {
        final String id;
        final Map<String, Integer> wordCounts = new HashMap<>(); // 词 -> 该意图内出现次数
        int totalTokens = 0;
        double logPrior = 0;
        Map<String, Double> tfidf = new HashMap<>(); // 词 -> tf*idf 权重（单位向量）

        Model(String id) {
            this.id = id;
        }
    }

    private static final List<Model> MODELS = new ArrayList<>();
    private static final Map<String, Double> IDF = new HashMap<>();
    /** 倒排索引：词 → 含该词的意图下标集合。推理时只给有重叠的意图算分。 */
    /** 精确问法速查：归一化后与训练问法完全一致时直接定意图，避免近义词抢分。 */
    private static final Map<String, String> EXACT = new HashMap<>();
    /** 一条问法被多个意图收录时不走速查，交给打分模型消歧。 */
    private static final Set<String> AMBIGUOUS_EXACT = new HashSet<>();

    private static final Map<String, Set<Integer>> INVERTED = new HashMap<>();
    private static int VOCAB;

    /**
     * 口语/同义词/错别字归一化：把玩家五花八门的说法统一到训练语料用词。
     *
     * BUG 修复记录（0.8.0）：
     * - 旧版注释说"按长度降序"但实际数组无序，导致「啥子」先被「啥」换成「什么子」。
     *   现在在 static 块里真正按 key 长度降序排序（长的先替换）。
     * - 删掉危险的 {"ba",""}：它会把 bamboo→mboo、barrel→rrel 切坏。
     * - 删掉自映射 {"为什么","为什么"} 和重复的 {"咋获得",...}、{"可不可以",...}。
     * - 新增大量同义词/错别字映射（凋零→凋灵、猪人→猪灵、地狱→下界…）。
     */
    private static final String[][] NORMALIZE_RAW = {
            // 口语疑问
            {"咋样", "怎么样"}, {"咋弄", "怎么做"}, {"咋做", "怎么做"}, {"怎么弄", "怎么做"},
            {"咋打", "怎么打"}, {"咋刷", "怎么刷"}, {"咋生", "怎么生"},
            {"咋获得", "怎么获得"}, {"咋找", "怎么找"}, {"咋用", "怎么用"},
            {"啥子", "什么"}, {"啥用", "什么用"}, {"有啥用", "有什么用"},
            {"为哈", "为什么"}, {"为啥", "为什么"}, {"为什", "为什么"},
            {"第几层", "多少层"}, {"几层", "多少层"}, {"哪层", "多少层"},
            {"好多", "多少"}, {"多少格", "多少"}, {"几格", "多少"},
            {"可不可以", "可以"}, {"能不能", "能"}, {"行不行", "能"},
            {"干啥", "什么"}, {"干嘛", "什么"}, {"唠嗑", "聊天"},
            {"咋", "怎么"}, {"啥", "什么"}, {"唠", "聊"},
            // 同义词 / 俗称 / 常见错别字
            {"凋零", "凋灵"}, {"凋零骷髅", "凋灵骷髅"},
            // 注意：不能把"猪人"统一成"猪灵"——piglin(猪人塔金粒) 与 piglin_beast(猪灵生物)
            // 是两个意图，归一化会让它们撞车。只修明显的错别字写法。
            {"地狱", "下界"}, {"地狱门", "下界门"}, {"地狱砖", "下界砖"},
            {"末界", "末地"}, {"jj怪", "苦力怕"},
            {"稿子", "镐"}, {"稿", "镐"}, {"镐子", "镐"},
            {"钻石镐头", "钻石镐"}, {"铁稿", "铁镐"},
            {"翡翠", "绿宝石"},
            {"附磨", "附魔"}, {"附摸", "附魔"}, {"经验修复", "经验修补"},
            {"末影珍蛛", "末影珍珠"}, {"矿车轨道", "铁轨"},
            // 英文术语统一
            {"minecraft", "我的世界"}, {"mc", "我的世界"},
    };

    /** 按 key 长度降序排好序的归一化表（BUG 修复：保证长词先替换）。 */
    private static final String[][] NORMALIZE;

    static {
        NORMALIZE = NORMALIZE_RAW.clone();
        java.util.Arrays.sort(NORMALIZE,
                (a, b) -> Integer.compare(b[0].length(), a[0].length()));
        if (!loadModel()) {
            train();
            VOCAB = buildVocabSize();
        }
    }

    /** 导出已训练模型，避免服务端每次冷启动重扫语料。 */
    public static void exportModel(String path) throws Exception {
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(
                new java.io.FileOutputStream(path))) {
            out.writeInt(0x414d4f44); // AMOD
            out.writeInt(MODELS.size());
            for (Model m : MODELS) {
                ModelIO.str(out, m.id);
                ModelIO.strIntMap(out, m.wordCounts);
                out.writeInt(m.totalTokens);
                out.writeDouble(m.logPrior);
                ModelIO.doubleMap(out, m.tfidf);
            }
            ModelIO.doubleMap(out, IDF);
            ModelIO.strIntSetMap(out, INVERTED);
            ModelIO.strMap(out, EXACT);
            ModelIO.strSet(out, AMBIGUOUS_EXACT);
            out.writeInt(VOCAB);
        }
    }

    private static boolean loadModel() {
        try (java.io.DataInputStream in = new java.io.DataInputStream(
                java.util.Objects.requireNonNull(ModelIO.open("ai-model.bin")))) {
            if (in.readInt() != 0x414d4f44) {
                return false;
            }
            int n = in.readInt();
            MODELS.clear();
            for (int i = 0; i < n; i++) {
                Model m = new Model(ModelIO.str(in));
                m.wordCounts.putAll(ModelIO.strIntMap(in));
                m.totalTokens = in.readInt();
                m.logPrior = in.readDouble();
                m.tfidf.putAll(ModelIO.doubleMap(in));
                MODELS.add(m);
            }
            IDF.putAll(ModelIO.doubleMap(in));
            INVERTED.putAll(ModelIO.strIntSetMap(in));
            EXACT.putAll(ModelIO.strMap(in));
            AMBIGUOUS_EXACT.addAll(ModelIO.strSet(in));
            VOCAB = in.readInt();
            return true;
        } catch (Exception e) {
            MODELS.clear();
            IDF.clear();
            INVERTED.clear();
            EXACT.clear();
            AMBIGUOUS_EXACT.clear();
            return false;
        }
    }

    /** 用 TrainingData 训练模型（类加载时一次）。 */
    private static void train() {
        long _t = System.nanoTime();
        TrainingData.Intent[] intents = TrainingData.INTENTS;
        int n = intents.length;
        // 1) 统计每个意图的词频 + 文档频率(df)
        Map<String, Integer> df = new HashMap<>();
        for (TrainingData.Intent intent : intents) {
            Model m = new Model(intent.id());
            for (String q : intent.questions()) {
                String key = exactKey(q);
                String prev = EXACT.putIfAbsent(key, intent.id());
                if (prev != null && !prev.equals(intent.id())) {
                    AMBIGUOUS_EXACT.add(key);
                }
                for (String w : tokenize(q)) {
                    m.wordCounts.merge(w, 1, Integer::sum);
                    m.totalTokens++;
                }
            }
            m.logPrior = Math.log(1.0 / n); // 均匀先验
            MODELS.add(m);
            for (String w : m.wordCounts.keySet()) {
                df.merge(w, 1, Integer::sum);
            }
        }
        // 2) IDF
        for (Map.Entry<String, Integer> e : df.entrySet()) {
            IDF.put(e.getKey(), Math.log((double) n / e.getValue()));
        }
        // 3) 每个意图的 TF-IDF 单位向量 + 构建倒排索引
        for (int idx = 0; idx < MODELS.size(); idx++) {
            Model m = MODELS.get(idx);
            double norm = 0;
            Map<String, Double> raw = new HashMap<>();
            for (Map.Entry<String, Integer> e : m.wordCounts.entrySet()) {
                double tf = (double) e.getValue() / m.totalTokens;
                double w = tf * IDF.getOrDefault(e.getKey(), 0.0);
                raw.put(e.getKey(), w);
                norm += w * w;
                // 倒排：这个词出现在 idx 这个意图里
                INVERTED.computeIfAbsent(e.getKey(), k -> new HashSet<>()).add(idx);
            }
            norm = Math.sqrt(norm);
            if (norm > 0) {
                for (Map.Entry<String, Double> e : raw.entrySet()) {
                    m.tfidf.put(e.getKey(), e.getValue() / norm);
                }
            }
        }
    }

    private static int buildVocabSize() {
        Set<String> all = new HashSet<>();
        for (Model m : MODELS) {
            all.addAll(m.wordCounts.keySet());
        }
        return Math.max(1, all.size());
    }

    /**
     * 推理：返回最匹配的意图与置信度分数。
     * 融合 = TF-IDF 余弦相似度(主) + 朴素贝叶斯后验(辅)。
     */
    public static Prediction predict(String question) {
        if (question == null || question.isEmpty()) {
            return new Prediction(null, 0);
        }
        String exactKey = exactKey(question);
        Prediction cached = PREDICT_CACHE.get(exactKey);
        if (cached != null) {
            return cached;
        }
        if (!AMBIGUOUS_EXACT.contains(exactKey)) {
            String exactId = EXACT.get(exactKey);
            if (exactId != null) {
                Prediction exact = new Prediction(exactId, 1.0);
                TOP_CACHE.put(exactKey, List.of(exact));
                return exact;
            }
        }
        List<String> tokens = tokenize(question);
        if (tokens.isEmpty()) {
            return new Prediction(null, 0);
        }
        // 问题词频（用于 TF-IDF）
        Map<String, Integer> qCount = new HashMap<>();
        for (String w : tokens) {
            qCount.merge(w, 1, Integer::sum);
        }
        // 问题 TF-IDF 向量
        Map<String, Double> qVec = new HashMap<>();
        double qNorm = 0;
        for (Map.Entry<String, Integer> e : qCount.entrySet()) {
            double tf = (double) e.getValue() / tokens.size();
            double w = tf * IDF.getOrDefault(e.getKey(), 0.0);
            qVec.put(e.getKey(), w);
            qNorm += w * w;
        }
        qNorm = Math.sqrt(qNorm);

        // 倒排索引：只在「含至少一个问题词」的意图里打分。
        // 零重叠的意图 TF-IDF 余弦必为 0、coverage 也为 0，算它们是浪费。
        Set<Integer> candidates = new HashSet<>();
        for (String w : qVec.keySet()) {
            Set<Integer> owners = INVERTED.get(w);
            if (owners != null) {
                candidates.addAll(owners);
            }
        }
        if (candidates.isEmpty()) {
            return new Prediction(null, 0);
        }

        // 真·学习模型（感知机权重）辅助打分
        double[] learned = LearnedModel.normalized(tokens.toArray(new String[0]));

        // 朴素贝叶斯原始分（只在候选集上归一，更快且区分度更高）
        Set<String> uniqTokens = new HashSet<>(tokens);
        Map<Integer, Double> nbRaw = new LinkedHashMap<>();
        double minNb = Double.MAX_VALUE, maxNb = -Double.MAX_VALUE;
        for (int idx : candidates) {
            Model m = MODELS.get(idx);
            double logP = m.logPrior;
            for (String w : uniqTokens) {
                double cond = (m.wordCounts.getOrDefault(w, 0) + 1.0)
                        / (m.totalTokens + VOCAB);
                logP += Math.log(cond);
            }
            nbRaw.put(idx, logP);
            minNb = Math.min(minNb, logP);
            maxNb = Math.max(maxNb, logP);
        }
        double nbRange = (maxNb - minNb) > 1e-9 ? (maxNb - minNb) : 1.0;

        // 融合打分：TF-IDF 余弦 + 朴素贝叶斯加成（按词汇覆盖度缩放）
        String bestId = null;
        double bestScore = -1;
        List<Prediction> topList = new ArrayList<>();
        for (int idx : candidates) {
            Model m = MODELS.get(idx);
            double dot = 0;
            int matched = 0;
            int exclusive = 0;
            // 单轮遍历：同时算余弦、匹配数、独占词数（避免第二轮遍历 qVec）
            for (Map.Entry<String, Double> e : qVec.entrySet()) {
                String word = e.getKey();
                Double mv = m.tfidf.get(word);
                if (mv != null) {
                    dot += e.getValue() * mv;
                    matched++;
                }
                Set<Integer> owners = INVERTED.get(word);
                if (owners != null && owners.size() == 1 && owners.contains(idx)) {
                    exclusive++;
                }
            }
            if (qNorm > 0) {
                dot /= qNorm;
            }
            double coverage = (double) matched / tokens.size();
            double nbNorm = (nbRaw.get(idx) - minNb) / nbRange;
            // 全新模型：学习权重为主判定，TF-IDF/NB 退为辅助信号。
            double score = Config.LEARNED_WEIGHT * learned[idx]
                    + 0.30 * dot + Config.NB_WEIGHT * nbNorm * coverage;
            // 独占词加成：裸专有名词（sanrinfo/xaero）只靠 TF-IDF 分数偏低，补一刀
            if (exclusive > 0) {
                score += Config.EXCLUSIVE_WEIGHT * ((double) exclusive / qVec.size());
            }
            topList.add(new Prediction(m.id, score));
            if (score > bestScore) {
                bestScore = score;
                bestId = m.id;
            }
        }
        topList.sort((a, b) -> Double.compare(b.score(), a.score()));
        if (topList.size() > 5) {
            topList = new ArrayList<>(topList.subList(0, 5));
        }
        Prediction result = new Prediction(bestId, bestScore);
        // 口语/同义/模糊理解：只在常规打分偏弱时接管，已训练问法不会走到这里。
        if (result.score() < 0.62) {
            Prediction enhanced = QueryUnderstanding.enhance(question, result);
            if (enhanced != null && enhanced.score() > result.score()) {
                result = enhanced;
            }
        }
        PREDICT_CACHE.put(exactKey, result);
        TOP_CACHE.put(exactKey, topList);
        return result;
    }

    /** 取最近一次 predict 的 top-N 候选（未命中缓存时会先算一次）。 */
    public static List<Prediction> topCandidates(String question) {
        if (question == null || question.isEmpty()) {
            return List.of();
        }
        String k = exactKey(question);
        List<Prediction> hit = TOP_CACHE.get(k);
        if (hit != null) {
            return hit;
        }
        predict(question);
        hit = TOP_CACHE.get(k);
        return hit == null ? List.of() : hit;
    }

    /** 给 LearnedModel 用的分词入口（AiModel 初始化完成后才调用，避免循环初始化）。 */
    static String[] tokensOf(String question) {
        return cachedTokens(question, false);
    }

    /** 学习模型专用：在单字+双字基础上再加三元词，特征更细。 */
    static String[] tokensWithTrigram(String question) {
        return cachedTokens(question, true);
    }

    private static String[] cachedTokens(String text, boolean trigram) {
        String k = (trigram ? "T#" : "N#") + text;
        String[] hit = TOKEN_CACHE.get(k);
        if (hit != null) {
            return hit;
        }
        String[] made = tokenize(text, trigram).toArray(new String[0]);
        TOKEN_CACHE.put(k, made);
        return made;
    }

    /** 分词：先口语归一化，再中文单字 + 相邻双字，英文/数字按连续串。 */
    private static List<String> tokenize(String text) {
        return tokenize(text, false);
    }

    private static List<String> tokenize(String text, boolean trigram) {
        List<String> out = new ArrayList<>();
        String s = normalize(text.toLowerCase(Locale.ROOT).trim());
        StringBuilder latin = new StringBuilder();
        List<String> cjk = new ArrayList<>();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetterOrDigit(c) && c < 128) {
                latin.append(c);
            } else {
                flushLatin(latin, out);
                if (Character.isLetterOrDigit(c)) {
                    cjk.add(String.valueOf(c));
                }
            }
        }
        flushLatin(latin, out);
        // 恶意超长输入只取前 120 个中文字符，避免推理被刷屏拖慢。
        if (cjk.size() > 40) {
            cjk.subList(40, cjk.size()).clear();
        }
        // 中文单字
        for (String ch : cjk) {
            if (!STOP.contains(ch)) {
                out.add(ch);
            }
        }
        // 中文双字 bigram（关键：带来泛化能力）
        for (int i = 0; i + 1 < cjk.size(); i++) {
            String big = cjk.get(i) + cjk.get(i + 1);
            if (!STOP.contains(big)) {
                out.add(big);
            }
        }
        if (trigram) {
            for (int i = 0; i + 2 < cjk.size(); i++) {
                String tri = cjk.get(i) + cjk.get(i + 1) + cjk.get(i + 2);
                if (!STOP.contains(tri)) {
                    out.add(tri);
                }
            }
        }
        return out;
    }

    /** 口语/同义词替换（按 NORMALIZE 顺序，长的在前）。 */
    /** 精确匹配用：去标点/空格/大小写 + 同义归一化。 */
    private static String exactKey(String text) {
        if (text == null) {
            return "";
        }
        return normalize(text.toLowerCase(Locale.ROOT)
                .replaceAll("[\\s?？!！。，,、~～：:;；\"'`]+", ""));
    }

    private static String normalize(String s) {
        String r = s;
        for (String[] pair : NORMALIZE) {
            if (r.contains(pair[0])) {
                r = r.replace(pair[0], pair[1]);
            }
        }
        return r;
    }

    /** 词里是否含疑问/虚词字（用于过滤"塔怎""么打"这种跨界 bigram）。 */
    private static boolean hasFunctionWord(String w) {
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            if (c == '怎' || c == '么' || c == '啥' || c == '吗' || c == '啊' || c == '呢'
                    || c == '吧' || c == '呀' || c == '的' || c == '了' || c == '在'
                    || c == '是' || c == '有' || c == '和' || c == '不' || c == '没'
                    || c == '被' || c == '把' || c == '给' || c == '能' || c == '会'
                    || c == '想' || c == '要' || c == '做' || c == '个' || c == '用'
                    || c == '我' || c == '你' || c == '为' || c == '什' || c == '多'
                    || c == '少' || c == '几' || c == '哪' || c == '那' || c == '这') {
                return true;
            }
        }
        return false;
    }

    private static void flushLatin(StringBuilder latin, List<String> out) {
        if (latin.length() > 0) {
            String w = latin.toString();
            if (!STOP.contains(w)) {
                out.add(w);
            }
            latin.setLength(0);
        }
    }

    /** 命中阈值：低于此分视为没听懂（参数集中在 Config）。 */
    public static final double THRESHOLD = Config.THRESHOLD;
    private static final Map<String, String> ANSWER_BY_ID = new HashMap<>();
    static {
        for (TrainingData.Intent it : TrainingData.INTENTS) {
            ANSWER_BY_ID.put(it.id(), it.answer());
        }
    }

    /** 只读推理缓存：同一个归一化问题不重复跑模型；访问顺序 LRU。 */
    private static final int CACHE_MAX = 8000;
    private static final Map<String, Prediction> PREDICT_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<String, Prediction>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Prediction> eldest) {
                    return size() > CACHE_MAX;
                }
            });
    /** 与 PREDICT_CACHE 对应的 top-N 候选，供 LLM 思考时做选择题。 */
    private static final Map<String, List<Prediction>> TOP_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<String, List<Prediction>>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<Prediction>> eldest) {
                    return size() > CACHE_MAX;
                }
            });
    private static final Map<String, String[]> TOKEN_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<String, String[]>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String[]> eldest) {
                    return size() > 20000;
                }
            });

    /**
     * 诊断信息（给"思考展示"用）：问题里哪些词命中了意图、命中几个、候选意图数。
     * 不用重新训练，复用已构建的索引，开销极小。
     */
    public record Diagnostics(String[] matchedWords, int matched, int candidates, double coverage) {
    }

    /** 完整推理快照：归一化后的文本、分词结果（供 @sanr 思考 指令展示）。 */
    public record Explain(String normalized, String[] tokens) {
    }

    /** 取归一化和分词快照。 */
    public static Explain explain(String question) {
        if (question == null || question.isEmpty()) {
            return new Explain("", new String[0]);
        }
        String normalized = normalize(question.toLowerCase(Locale.ROOT).trim());
        List<String> tokens = tokenize(question);
        return new Explain(normalized, tokens.toArray(new String[0]));
    }

    /** 取某次提问的诊断信息（基于当前最佳意图）。 */
    public static Diagnostics diagnose(String question, String intentId) {
        if (question == null || question.isEmpty()) {
            return new Diagnostics(new String[0], 0, 0, 0);
        }
        List<String> tokens = tokenize(question);
        if (tokens.isEmpty() || intentId == null) {
            return new Diagnostics(new String[0], 0, 0, 0);
        }
        int idx = -1;
        for (int i = 0; i < MODELS.size(); i++) {
            if (MODELS.get(i).id.equals(intentId)) {
                idx = i;
                break;
            }
        }
        if (idx < 0) {
            return new Diagnostics(new String[0], 0, 0, 0);
        }
        Model m = MODELS.get(idx);
        Set<String> uniq = new HashSet<>();
        for (String w : tokens) {
            if (m.tfidf.containsKey(w)) {
                uniq.add(w);
            }
        }
        // 取信息量最高的几个词作为"关键词"展示。
        // 过滤跨界 bigram 垃圾（如「刷铁塔怎么弄」里跨出「塔怎」「么弄」这种没意义的词）。
        String[] words = uniq.stream()
                .filter(w -> !hasFunctionWord(w))
                .sorted((a, b) -> Integer.compare(b.length(), a.length()))
                .limit(3)
                .toArray(String[]::new);
        if (words.length == 0) {
            words = uniq.stream()
                    .sorted((a, b) -> Integer.compare(b.length(), a.length()))
                    .limit(2)
                    .toArray(String[]::new);
        }
        Set<Integer> others = new HashSet<>();
        for (String w : uniq) {
            Set<Integer> owners = INVERTED.get(w);
            if (owners != null) {
                others.addAll(owners);
            }
        }
        return new Diagnostics(words, uniq.size(), others.size(),
                (double) uniq.size() / tokens.size());
    }

    /** 按意图 id 取标准答案。 */
    public static String answerOf(String intentId) {
        if (intentId == null) {
            return null;
        }
        return ANSWER_BY_ID.get(intentId);
    }

    private AiModel() {
    }
}
