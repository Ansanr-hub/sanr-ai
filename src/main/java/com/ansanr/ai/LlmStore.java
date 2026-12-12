package com.ansanr.ai;

import java.util.concurrent.atomic.AtomicBoolean;

/** 本地小 LLM 开关（默认关闭；服务端装好 Ollama 后由管理员打开）。 */
public final class LlmStore {

    private static final AtomicBoolean ENABLED = new AtomicBoolean(false);
    /** 最近一次 LLM 思考理由（线程隔离，给「思考」显示）。 */
    private static final ThreadLocal<String> LAST_THOUGHT = new ThreadLocal<>();

    public static boolean enabled() {
        return ENABLED.get();
    }

    public static void setThought(String thought) {
        LAST_THOUGHT.set(thought);
    }

    /** 读取并清空本线程最近一次思考理由。 */
    public static String takeThought() {
        String t = LAST_THOUGHT.get();
        LAST_THOUGHT.remove();
        return t;
    }

    public static void set(boolean value) {
        ENABLED.set(value);
    }

    private LlmStore() {
    }
}
