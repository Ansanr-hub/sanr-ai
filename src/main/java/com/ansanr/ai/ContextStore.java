package com.ansanr.ai;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每个玩家的对话上下文（最近几轮问答），用于指代消解与省略补全。
 *
 * 线程安全：用 ConcurrentHashMap 按玩家名隔离；每个玩家的双端队列用 synchronized 保护。
 * 实际运行中后台是单线程池串行访问，这里加锁是为了让多线程测试也安全。
 */
public final class ContextStore {

    /** 一轮问答记录。 */
    public record Turn(String question, String intentId, String answer, long time) {
    }

    /** 超过这个时间没说话就忘掉（5 分钟）。 */
    private static final long STALE_MS = Config.CONTEXT_STALE_MS;
    /** 每个玩家最多记住几轮。 */
    private static final int MAX_TURNS = Config.CONTEXT_TURNS;
    /** 最多记住多少玩家，防止有人刷不同名字撑爆内存。 */
    private static final int MAX_PLAYERS = Config.CONTEXT_MAX_PLAYERS;

    private static final Map<String, Deque<Turn>> STORE = new ConcurrentHashMap<>();

    /** 记录一轮「有效知识回答」。闲聊/计算/兜底不记录，避免污染上下文。 */
    public static void record(String player, String question, String intentId, String answer) {
        if (player == null || player.isEmpty() || intentId == null) {
            return;
        }
        // 容量检查与淘汰必须原子，否则并发下超过上限后各线程抢删同一个 oldest。
        synchronized (ContextStore.class) {
            recordInternal(player, question, intentId, answer);
        }
    }

    private static void recordInternal(String player, String question, String intentId, String answer) {
        Deque<Turn> deque = STORE.computeIfAbsent(player, k -> new ArrayDeque<>());
        synchronized (deque) {
            deque.addLast(new Turn(question, intentId, answer, System.currentTimeMillis()));
            while (deque.size() > MAX_TURNS) {
                deque.removeFirst();
            }
        }
        while (STORE.size() > MAX_PLAYERS) {
            evictOldest();
        }
    }

    /** 取该玩家最近一轮（过期返回 null 并清除）。 */
    public static Turn last(String player) {
        if (player == null) {
            return null;
        }
        Deque<Turn> deque = STORE.get(player);
        if (deque == null) {
            return null;
        }
        synchronized (deque) {
            Turn t = deque.peekLast();
            if (t == null) {
                return null;
            }
            if (System.currentTimeMillis() - t.time() > STALE_MS) {
                STORE.remove(player, deque);
                return null;
            }
            return t;
        }
    }

    /** 取该玩家最近 n 轮（新的在前），用于扩展测试。 */
    public static List<Turn> recent(String player, int n) {
        List<Turn> out = new ArrayList<>();
        if (player == null || n <= 0) {
            return out;
        }
        Deque<Turn> deque = STORE.get(player);
        if (deque == null) {
            return out;
        }
        synchronized (deque) {
            List<Turn> all = new ArrayList<>(deque);
            for (int i = all.size() - 1; i >= 0 && out.size() < n; i--) {
                Turn t = all.get(i);
                if (System.currentTimeMillis() - t.time() <= STALE_MS) {
                    out.add(t);
                }
            }
        }
        return out;
    }

    /** 清空所有上下文（测试用）。 */
    public static void clear() {
        STORE.clear();
    }

    /** 当前记住的玩家数（测试用）。 */
    public static int size() {
        return STORE.size();
    }

    /** 超容量时删掉最久没说话的玩家。 */
    private static void evictOldest() {
        String oldestPlayer = null;
        long oldestTime = Long.MAX_VALUE;
        for (Map.Entry<String, Deque<Turn>> e : STORE.entrySet()) {
            Deque<Turn> d = e.getValue();
            synchronized (d) {
                Turn t = d.peekLast();
                long time = t == null ? 0L : t.time();
                if (time < oldestTime) {
                    oldestTime = time;
                    oldestPlayer = e.getKey();
                }
            }
        }
        if (oldestPlayer != null) {
            STORE.remove(oldestPlayer);
        }
    }

    private ContextStore() {
    }
}
