package com.ansanr.ai;

/**
 * 上下文消歧（零依赖，可独立测试）：判断问题是不是在「接上文」，
 * 以及从上一轮问题里提取一个简短话题名，用于回复里的提示。
 */
public final class ContextResolver {

    /** 以这些词开头 = 在指代上一轮话题（如「它掉什么」「刚才那个怎么做」）。 */
    private static final String[] REF_PREFIX = {
            "它", "他", "她", "这个", "那个", "这玩意", "那玩意", "这东西", "那东西",
            "刚才", "上面", "前面", "上次", "前者", "后者", "接着说", "继续说", "你说的"
    };

    /** 以这些词结尾 = 在指代上一轮话题（如「怎么打它」「那玩意在哪」）。 */
    private static final String[] REF_SUFFIX = {
            "它", "他", "她", "这个", "那个", "这玩意", "那玩意", "这东西", "那东西"
    };

    /**
     * 是否指代上一轮。限制长度，避免把正常长问题误判成指代。
     */
    public static boolean isReferential(String q) {
        if (q == null) {
            return false;
        }
        String s = q.trim();
        if (s.isEmpty() || s.length() > 14) {
            return false;
        }
        for (String w : REF_PREFIX) {
            if (s.startsWith(w)) {
                return true;
            }
        }
        for (String w : REF_SUFFIX) {
            if (s.endsWith(w)) {
                return true;
            }
        }
        return false;
    }

    /** 省略句几乎都以疑问词开头；完整问题以主题名词开头，不应被上文带偏。 */
    private static final String[] ELLIPSIS_START = {
            "要", "需要", "多少", "几", "怎么", "咋", "啥", "什么", "为什么",
            "如何", "哪", "谁", "然后", "接着", "还有"
    };

    /** 追问句式："还要我干xxx吗""接下来呢""然后干嘛""还得怎么做" → 沿用上一轮话题。 */
    public static boolean isFollowUp(String q) {
        if (q == null) {
            return false;
        }
        String s = q.trim();
        if (s.length() > 16) {
            return false;
        }
        String[] prefixes = {
                "还要我", "还用我", "需要我", "得我", "还要干", "还要做", "还得",
                "接下来", "然后呢", "然后干", "接着呢", "下面呢", "之后呢",
                "下一步", "然后怎么", "还需要", "还要啥", "还要什么", "还差什么"
        };
        for (String p : prefixes) {
            if (s.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    /** 语义残缺/意义不明：很短且没有明确实义，给引导而不是硬猜。 */
    public static boolean isVague(String q) {
        if (q == null) {
            return false;
        }
        String s = q.trim();
        String[] vague = {"这个", "那个", "啥", "什么", "咋", "怎么", "为什么",
                "啥意思", "什么意思", "怎么说", "怎么回事", "你是谁", "谁能告诉我",
                "那血条呢", "血条呢", "血条", "那床呢", "那入口呢"};
        for (String v : vague) {
            if (s.equals(v)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 是否像省略句（短 + 以疑问词开头）。
     * 「要多少村民」「怎么做」「啥意思」算；「牛顿三定律」「金粒怎么刷」「asdkj」不算。
     */
    public static boolean looksElliptical(String q) {
        if (q == null) {
            return false;
        }
        String s = q.trim();
        if (s.isEmpty() || s.length() > 8) {
            return false;
        }
        for (String w : ELLIPSIS_START) {
            if (s.startsWith(w)) {
                return true;
            }
        }
        return false;
    }

    /** 「生物呢」「钻石呢」这种换话题追问：沿用上一轮的范围（mc的/我的世界的…）。 */
    public static boolean isTopicContinuation(String q) {
        if (q == null) {
            return false;
        }
        String s = q.trim().replaceAll("[?？!！。，,]", "");
        s = s.replaceAll("^(那么|至于|那)(?=[^个])", "");
        s = s.replaceAll("(有哪些|是什么|都有哪些)$", "");
        if (s.length() < 2 || s.length() > 7 || !s.matches(".*[\\u4e00-\\u9fff].*")) {
            return false;
        }
        if (isReferential(s) || isFollowUp(s) || isVague(s) || !domainOf(s).isEmpty()) {
            // 自带「的/里/中」范围的已经是完整问题，不再是省略句。
            return false;
        }
        for (String w : ELLIPSIS_START) {
            if (s.startsWith(w)) {
                return false;
            }
        }
        for (String w : new String[]{"怎么", "咋", "什么", "啥", "为什么", "多少", "哪", "谁", "几"}) {
            if (s.contains(w)) {
                return false;
            }
        }
        return true;
    }

    /** 「mc的群系是什么」→「mc的」；没有范围前缀就返回空串。 */
    public static String domainOf(String question) {
        if (question == null) {
            return "";
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(.{1,8}?)(的|里面|当中|里|中)")
                .matcher(question);
        if (m.find()) {
            return m.group(1) + m.group(2);
        }
        return "";
    }

    /** 把上一轮范围和本轮新话题拼成完整问题：「mc的群系是什么」+「生物呢」→「mc的生物有哪些」。 */
    public static String continueTopic(String lastQuestion, String current) {
        String core = current == null ? "" : current.trim().replaceAll("[?？!！。，,]", "");
        core = core.replaceAll("^(那么|至于|那)(?=[^个])", "")
                .replaceAll("(呢|吗|有哪些|是什么|都有哪些)$", "");
        String domain = domainOf(lastQuestion);
        if (!domain.isEmpty()) {
            return domain + core + "有哪些";
        }
        // 没有 mc的/下界的 这种范围前缀时，用上一轮话题补上：
        // 「末影龙怎么打」+「那血条呢」→「末影龙血条有哪些」，而不是裸问「血条有哪些」。
        String topic = topicOf(lastQuestion, null);
        return topic.isEmpty() ? core + "有哪些" : topic + core + "有哪些";
    }

    /**
     * 从上一轮问题里提取话题短语（去掉问法词），如「刷铁塔咋弄」→「刷铁塔」。
     */
    public static String topicOf(String question, String intentId) {
        if (question == null || question.isEmpty()) {
            return intentId == null ? "刚才" : intentId;
        }
        String s = question.replaceAll("[?？!！。,，、~～：:;；]", "");
        s = s.replaceAll("怎么|咋|如何|什么|啥|为什么|多少|几|吗|呢|啊|吧|一下|请问|帮我|告诉我|的|了", "");
        s = s.replaceAll("[^\\p{L}\\p{N}]", "");
        // 去掉结尾残留的动作词：「刷铁塔弄」→「刷铁塔」、「末影龙打」→「末影龙」
        s = s.replaceAll("(弄|打|做|搞|刷|用|有|是|在)+$", "");
        if (s.isEmpty()) {
            return intentId == null ? "刚才" : intentId;
        }
        return s.length() > 8 ? s.substring(0, 8) : s;
    }

    private ContextResolver() {
    }
}
