package com.ansanr.ai;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每个玩家最近一次推理的完整轨迹（供 @sanr 思考 指令查看）。
 * 纯内存、单线程池写、ConcurrentHashMap 保证可见性。
 */
public final class TraceStore {

    /** 一次推理的快照。 */
    public record Trace(
            String question,
            String normalized,
            String[] tokens,
            String[] matchedWords,
            String intentId,
            double score,
            double threshold,
            int candidates,
            boolean usedContext,
            String contextTopic,
            String answerPreview
    ) {
    }

    private static final Map<String, Trace> LAST = new ConcurrentHashMap<>();

    public static void record(String player, Trace trace) {
        if (player == null || trace == null) {
            return;
        }
        LAST.put(player, trace);
    }

    public static Trace last(String player) {
        return player == null ? null : LAST.get(player);
    }

    public static void clear() {
        LAST.clear();
    }

    private TraceStore() {
    }
}
