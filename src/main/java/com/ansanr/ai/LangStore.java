package com.ansanr.ai;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每个玩家的语言偏好（中文/英文）。默认中文。
 */
public final class LangStore {

    public enum Lang { ZH, EN }

    private static final Map<String, Lang> PREFS = new ConcurrentHashMap<>();

    /** 切到英文：@sanr english / en / 英文。 */
    private static final Set<String> TO_EN = Set.of("english", "en", "英文", "英语", "切英文", "切换英文");
    /** 切回中文：@sanr chinese / zh / 中文。 */
    private static final Set<String> TO_ZH = Set.of("chinese", "zh", "cn", "中文", "汉语", "切中文", "切换中文");

    public static Lang get(String player) {
        return player == null ? Lang.ZH : PREFS.getOrDefault(player, Lang.ZH);
    }

    /** 若是切换指令，返回切换后的提示文本；否则返回 null。 */
    public static String toggle(String player, String question) {
        if (question == null || player == null) {
            return null;
        }
        String q = question.trim().toLowerCase(java.util.Locale.ROOT);
        if (TO_EN.contains(q)) {
            PREFS.put(player, Lang.EN);
            return "§7[语言]§f 已切换到 §aEnglish§f. Ask me anything in English or Chinese!";
        }
        if (TO_ZH.contains(q)) {
            PREFS.put(player, Lang.ZH);
            return "§7[语言]§f 已切换回 §a中文§f，随便问～";
        }
        return null;
    }

    public static void clear() {
        PREFS.clear();
    }
}
