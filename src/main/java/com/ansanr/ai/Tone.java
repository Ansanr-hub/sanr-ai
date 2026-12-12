package com.ansanr.ai;

import java.util.Locale;

/**
 * 回复语气层：把干巴巴的知识答案包装得像个活人在群里说话。
 * - 开场白随问题类型/问题哈希变化，不每次都一样
 * - 带上提问者的名字，让全员知道是谁在问
 * - 结尾偶尔加一句俏皮话
 * 所有文本仍走 sendSystemMessage 广播给全服。
 */
public final class Tone {

    /** 知识类开场白（带 {P} 占位符 = 机器人名 sanr）。 */
    private static final String[] OPEN = {
            "§b[{P}]§f 问的这个我会～ ",
            "§b[{P}]§f 这个我熟，听我说：",
            "§b[{P}]§f 好问题！答案来了——",
            "§b[{P}]§f 嘿嘿，这个刚好我会：",
            "§b[{P}]§f 来来来，划重点：",
            "§b[{P}]§f 这个我背得下来：",
            "§b[{P}]§f 稍等，让我翻翻小本本……找到了：",
    };

    /** 计算类开场白。 */
    private static final String[] MATH_OPEN = {
            "§b[{P}]§f 这题简单，秒算：",
            "§b[{P}]§f 掏出小算盘——",
            "§b[{P}]§f 心算一下哈：",
    };

    /** 接上文（指代/省略）开场白，{T} = 上一轮话题。 */
    private static final String[] CONTEXT_OPEN = {
            "§b[{P}]§f 接着刚才的「{T}」说～ ",
            "§b[{P}]§f 顺着「{T}」这个话题：",
            "§b[{P}]§f 还是刚才那个「{T}」，",
            "§b[{P}]§f 接上文「{T}」：",
    };

    /** 兜底（没听懂）开场白。 */
    private static final String[] MISS_OPEN = {
            "§b[{P}]§f 啊？这个我真不会……",
            "§b[{P}]§f 嗯？没听懂你说的：",
            "§b[{P}]§f 这个超纲了，我只会这些：",
    };

    /** 结尾俏皮话（偶尔加，按哈希决定）。 */
    private static final String[] TAIL = {
            "\n§7（还有啥想问的，接着 @sanr 我就行）",
            "\n§7（我还在学，不会的问就是我菜）",
            "\n§7（有用的话点个赞呗，虽然我没法收）",
            "", "", "", // 多数时候不加尾巴，避免刷屏
    };

    /**
     * 把答案包装成有人味的广播文本（无上下文）。
     */
    public static String wrap(String player, String raw, String question) {
        return wrap(player, raw, question, null);
    }

    /**
     * 把答案包装成有人味的广播文本。
     *
     * @param player        提问者名字
     * @param raw           原始答案
     * @param question      原问题（用于哈希选择开场白，保证同一问题风格稳定 + 判断类型）
     * @param contextTopic  接上文的话题（null = 没接上下文）
     */
    public static String wrap(String player, String raw, String question, String contextTopic) {
        int h = question == null ? 0 : question.hashCode();
        String[] open;
        boolean isMath = looksLikeMath(question);
        boolean isChitchat = raw.contains("我只会答题") || raw.contains("不会闲聊");
        boolean isMiss = raw.contains("没太懂") || raw.contains("没听懂");
        if (isChitchat) {
            // 闲聊回复自带语气，不再套知识开场白
            return "§b[sanr]§f " + (player == null ? "" : "@" + player + " ") + raw;
        }
        if (isMath) {
            open = MATH_OPEN;
        } else if (isMiss) {
            open = MISS_OPEN;
        } else if (contextTopic != null && !contextTopic.isEmpty()) {
            open = CONTEXT_OPEN;
        } else {
            open = OPEN;
        }
        String head = open[Math.floorMod(h, open.length)]
                .replace("{P}", "sanr")
                .replace("{T}", contextTopic == null ? "" : contextTopic);
        head = head.replace("§b[sanr]§f ", "§b[sanr]§f " + (player == null ? "" : "@" + player + " "));
        String tail = isMiss ? "" : TAIL[Math.floorMod(h / 7, TAIL.length)];
        return head + raw + tail;
    }

    private static boolean looksLikeMath(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        boolean digit = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isDigit(c)) {
                digit = true;
            } else if (!(c == '+' || c == '-' || c == '*' || c == '/' || c == '%' || c == '^'
                    || c == '(' || c == ')' || c == '.' || c == ' '
                    || c == '×' || c == '÷' || c == '（' || c == '）'
                    || Character.isLetter(c))) {
                return false;
            }
        }
        return digit;
    }

    private Tone() {
    }
}
