package com.ansanr.ai;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家成就/夸奖记忆：记住玩家说过自己做过的事（"我建了刷铁塔""我打了末影龙"），
 * 之后对话时偶尔自然提起，夸一句。每个玩家最多记 8 条，纯内存。
 */
public final class PraiseStore {

    public record Deed(String text, long time) {
    }

    private static final Map<String, Deque<Deed>> DEEDS = new ConcurrentHashMap<>();
    private static final int MAX_DEEDS = 8;
    /** 记忆有效期：7 天。 */
    private static final long STALE_MS = 7L * 24 * 60 * 60 * 1000;

    /** 玩家说自己做了某事时记一笔（"我建了刷铁塔"）。 */
    public static void remember(String player, String deed) {
        if (player == null || deed == null || deed.isEmpty()) {
            return;
        }
        Deque<Deed> d = DEEDS.computeIfAbsent(player, k -> new ArrayDeque<>());
        synchronized (d) {
            d.addLast(new Deed(deed, System.currentTimeMillis()));
            while (d.size() > MAX_DEEDS) {
                d.removeFirst();
            }
        }
    }

    /** 取一条最近的成就（用于夸奖），过期返回 null。 */
    public static Deed recent(String player) {
        if (player == null) {
            return null;
        }
        Deque<Deed> d = DEEDS.get(player);
        if (d == null) {
            return null;
        }
        synchronized (d) {
            Deed last = d.peekLast();
            if (last == null || System.currentTimeMillis() - last.time() > STALE_MS) {
                return null;
            }
            return last;
        }
    }

    /** 从问题里检测「我做了xxx」的成就表达，返回可记的内容；不是则返回 null。 */
    public static String detectDeed(String question) {
        if (question == null) {
            return null;
        }
        String q = question.trim();
        if (!q.contains("我")) {
            return null;
        }
        String[] markers = {"我建了", "我造了", "我做了", "我刷了", "我打了", "我杀了",
                "我挖到", "我找到", "我搞了", "我终于", "我刚"};
        for (String m : markers) {
            int at = q.indexOf(m);
            if (at >= 0) {
                String deed = q.substring(at).replaceAll("[。！？!?\\s]+$", "");
                if (deed.length() <= 30) {
                    return deed;
                }
            }
        }
        return null;
    }

    /** 判断是否"夸我"请求。 */
    public static boolean isPraiseRequest(String question) {
        if (question == null) {
            return false;
        }
        String q = question.trim();
        return q.equals("夸我") || q.equals("夸夸我") || q.equals("表扬我")
                || q.equalsIgnoreCase("praise me") || q.equals("我厉害吗");
    }

    public static void clear() {
        DEEDS.clear();
    }

    private PraiseStore() {
    }
}
