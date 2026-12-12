package com.ansanr.ai;

import java.util.Locale;

/**
 * 思考展示层（零依赖）：在答案前插一句简短的"内心推理"，让人味更真实。
 * 不是真的思维链推理，只是把模型已有的诊断信息用口语讲出来：
 * "让我想想——『刷铁』『村民』这几个词，像是问刷铁机…"
 *
 * 按问题哈希选模板，同一个问题的思考说法稳定，不会每次乱变。
 */
public final class Thinking {

    /** 知识类思考开场（{K} = 关键词，{I} = 意图中文名）。 */
    private static final String[] KNOW = {
            "§7(琢磨一下：『{K}』→ 应该是{I}…找到了)§f\n",
            "§7(让我想想，{K} 这几个字像是{I}…)§f\n",
            "§7(嗯，关键词 {K}，我判定是{I}，答案来了)§f\n",
            "§7(心里过一遍：{K} → {I}，对上了)§f\n",
    };

    /** 计算类思考开场。 */
    private static final String[] MATH = {
            "§7(掏出小算盘，先算起来…)§f\n",
            "§7(嗯，这是道算术题，按优先级算…)§f\n",
            "§7(让我掰手指数数…)§f\n",
    };

    /** 兜底类思考开场。 */
    private static final String[] MISS = {
            "§7(翻了翻小本本，没找到对应的…)§f\n",
            "§7(想了半天，这个我真没学过…)§f\n",
            "§7(脑子转了一圈，没匹配上…)§f\n",
    };

    /**
     * 给答案加一句思考前缀。
     *
     * @param raw      原始答案
     * @param question 原问题
     * @param intentId 命中的意图（null = 兜底）
     * @param diag     模型诊断（可为 null）
     */
    public static String decorate(String raw, String question, String intentId,
                                  AiModel.Diagnostics diag) {
        if (!Config.SHOW_THINKING) {
            return raw;
        }
        int h = question == null ? 0 : question.hashCode();
        boolean math = isMath(raw);
        boolean miss = raw.contains("没太懂") || raw.contains("没听懂");
        boolean chitchat = raw.contains("我只会答题") || raw.contains("不会闲聊");
        if (chitchat) {
            return raw; // 闲聊回复自带语气，不用思考
        }
        String[] pool = math ? MATH : miss ? MISS : KNOW;
        String line = pool[Math.floorMod(h, pool.length)];
        if (math || miss || diag == null) {
            return line + raw;
        }
        String keys = diag.matchedWords().length == 0
                ? (question == null ? "这个问题" : question) : String.join("、", diag.matchedWords());
        String name = intentName(intentId);
        return line.replace("{K}", keys).replace("{I}", name) + raw;
    }

    /** 意图 id → 中文名（思考展示用，只映射常见大类）。 */
    private static String intentName(String id) {
        if (id == null) {
            return "这个话题";
        }
        String s = id.toLowerCase(Locale.ROOT);
        if (s.contains("iron")) return "刷铁机";
        if (s.contains("villager") || s.contains("trade") || s.contains("breed")) return "村民";
        if (s.contains("redstone") || s.contains("piston") || s.contains("comparator")) return "红石";
        if (s.contains("piglin") || s.contains("gold")) return "猪人塔";
        if (s.contains("ender") || s.contains("dragon")) return "末地";
        if (s.contains("nether")) return "下界";
        if (s.contains("biome")) return "群系";
        if (s.contains("command") || s.contains("nbt") || s.contains("datapack")) return "指令";
        if (s.contains("enchant") || s.contains("armor") || s.contains("potion")) return "附魔酿造";
        if (s.contains("farm") || s.contains("crop") || s.contains("tree")) return "农场";
        if (s.contains("mob") || s.contains("creeper") || s.contains("zombie")) return "生物";
        if (s.contains("real")) return "常识";
        if (s.contains("help")) return "帮助";
        return "这个话题";
    }

    private static boolean isMath(String raw) {
        // 计算答案形如 "§764*32§f §a= §f§a2048§f"
        return raw.contains("§a=") && raw.matches(".*\\d.*");
    }

    private Thinking() {
    }
}
