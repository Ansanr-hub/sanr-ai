package com.ansanr.ai;

import java.util.Locale;

/**
 * 纯文本工具（零依赖，可独立测试）：闲聊检测 + 算式预判。
 */
public final class TextUtil {

    /** 闲聊/打招呼/无意义短句：没有知识意图，不该让模型硬猜。 */
    private static final String[] CHITCHAT = {
            "你好", "嗨", "hi", "hello", "在吗", "在不在", "有人吗", "早", "早上好", "晚安",
            "吃了吗", "吃饭了没", "吃饭没", "干嘛呢", "干啥呢", "在干嘛", "在干啥",
            "天气不错", "今天天气", "好久不见", "谢谢", "thanks", "再见", "拜拜",
            "随便聊聊", "唠嗑", "哈哈", "呵呵", "嘿嘿", "哈哈哈", "lol", "233",
            // 日常闲聊问句（不是知识问题，别被常识/游戏意图抢）
            "吃什么", "吃啥", "晚上吃", "中午吃", "今天吃", "吃啥好", "吃什么好",
            "干嘛", "干啥", "无聊", "好无聊", "陪我聊", "说个笑话",
    };

    /** 闲聊兜底回复。 */
    public static final String CHITCHAT_REPLY =
            "嘿～我只会答题不会闲聊哈 §7(笑)§f 想问 MC 机制/生物/物品/群系/指令，或者算术，直接说就行～";

    /** 常见打招呼/道谢给更自然的回复，其余走兜底。 */
    public static String chitchatReply(String q) {
        String s = q == null ? "" : q.toLowerCase(Locale.ROOT).trim();
        if (s.equals("你好") || s.equals("嗨") || s.equals("hi") || s.equals("hello") || s.equals("在吗")) {
            return "你好呀～想问 MC 啥直接 §a@sanr 问题§f 就行，我全服广播回答。";
        }
        if (s.contains("谢谢") || s.equals("thanks") || s.contains("感谢")) {
            return "不客气～有 MC 问题随时 @sanr 问。";
        }
        if (s.equals("晚安") || s.equals("拜拜") || s.equals("再见")) {
            return "拜拜～下次有问题再喊我。";
        }
        return CHITCHAT_REPLY;
    }

    public static boolean isChitchat(String q) {
        if (q == null) {
            return true;
        }
        String s = q.toLowerCase(Locale.ROOT).trim();
        if (s.length() <= 2) {
            return true;
        }
        // 纯 ASCII 字母且不含任何元音 → 键盘乱敲（asdkj、qwrtp）
        if (s.matches("[a-z]{3,}") && !s.matches(".*[aeiou].*")) {
            return true;
        }
        // "还要我干嘛吗""还需要我做啥"是追问，不是闲聊
        if (s.contains("还要我") || s.contains("还需要") || s.contains("还得")) {
            return false;
        }
        for (String c : CHITCHAT) {
            if (s.equals(c) || (s.length() <= 8 && s.contains(c))) {
                return true;
            }
        }
        return false;
    }

    /** 粗判是否像算式：只含数字、运算符、括号、函数和空白。 */
    public static boolean looksLikeMath(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        boolean hasDigit = false;
        boolean hasCnDigit = false;
        boolean hasCnOp = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isDigit(c)) {
                hasDigit = true;
            } else if ("零一二三四五六七八九十百千两".indexOf(c) >= 0) {
                hasCnDigit = true;
            } else if ("加减乘除".indexOf(c) >= 0) {
                hasCnOp = true;
            } else if ("算计帮请问等多少？?一下呢啊呀吧嘛哦哈".indexOf(c) >= 0) {
                // 中文算式的常见前后缀，允许
            } else if (!(c == '+' || c == '-' || c == '*' || c == '/' || c == '%' || c == '^'
                    || c == '(' || c == ')' || c == '.' || c == ' '
                    || c == '×' || c == '÷' || c == '（' || c == '）' || c == '=' 
                    || Character.isLetter(c))) {
                return false;
            }
        }
        if (hasCnDigit && hasCnOp) {
            return true; // 「十加五」「五减三」
        }
        return hasDigit;
    }

    private TextUtil() {
    }
}
