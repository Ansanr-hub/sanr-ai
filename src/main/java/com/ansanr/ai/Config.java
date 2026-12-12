package com.ansanr.ai;

/**
 * 模型与回答的统一调参入口。所有"魔法数字"集中在这里，方便调优。
 * 纯常量，零依赖。
 */
public final class Config {

    /**
     * 命中阈值：低于此分视为没听懂。
     * 0.32 依据实测：真实问题最低分 0.410，无关噪声最高 0.27，中间留大余量。
     * 旧值 0.24 会让「随便说个完全没听过的东西」这类噪声硬猜成 fishing。
     */
    public static final double THRESHOLD = 0.27;

    /** 全新学习模型（感知机权重）在主判定中的比重。 */
    public static final double LEARNED_WEIGHT = 0.08;

    /** 朴素贝叶斯加成权重（乘在归一化后验上）。 */
    public static final double NB_WEIGHT = 0.25;

    /** 独占词加成：某个词只属于一个意图时，是强信号。 */
    public static final double EXCLUSIVE_WEIGHT = 0.35;

    /** 上下文省略补全的置信度窗口：太低(乱码)或太高(已确定)都不补全。 */
    public static final double ELLIPSIS_MIN = 0.20;
    public static final double ELLIPSIS_MAX = 0.60;

    /** 玩家上下文：每人最多几轮、几分钟过期、最多记几个玩家。 */
    public static final int CONTEXT_TURNS = 3;
    public static final long CONTEXT_STALE_MS = 5L * 60 * 1000;
    public static final int CONTEXT_MAX_PLAYERS = 128;

    /** 后台推理队列容量（防刷屏）。 */
    public static final int WORKER_QUEUE = 32;

    /** 是否展示"思考过程"（回复里带简短推理轨迹）。 */
    public static final boolean SHOW_THINKING = true;

    private Config() {
    }
}
