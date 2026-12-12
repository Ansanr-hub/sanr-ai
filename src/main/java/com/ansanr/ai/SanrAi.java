package com.ansanr.ai;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Sanr AI —— 服务端内置轻量意图模型问答 + 计算器机器人。
 * 玩家聊天栏发 @sanr <问题>，机器人回复，全服可见。纯本地、零联网、零外部依赖。
 *
 * 线程模型：
 * - 主线程只做触发词解析（微秒级），不跑模型推理
 * - 推理丢到后台单线程池（AnswerEngine 纯计算、静态模型训练后只读，线程安全）
 * - 后台算完用 server.execute() 切回主线程发消息（MC 要求消息发送在主线程）
 * - 关服时 SERVER_STOPPING 优雅关闭线程池
 */
public final class SanrAi implements ModInitializer {

    public static final Logger LOG = LoggerFactory.getLogger("sanr-ai");
    private static final String TRIGGER = "@sanr";

    /** 后台推理线程：2 个低优先级守护线程 + 有界队列（防刷屏堆积）。 */
    private static final ExecutorService WORKER = new ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(Config.WORKER_QUEUE),
            r -> {
                Thread t = new Thread(r, "sanr-ai-worker");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY + 1); // 低于 Minecraft 主线程
                return t;
            },
            new ThreadPoolExecutor.DiscardPolicy() // 队列满(32)直接丢弃，保护主线程
    );
    private static final AtomicInteger DROPPED = new AtomicInteger();

    @Override
    public void onInitialize() {
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, bound) -> {
            final String text = message.signedContent();
            if (text == null) {
                return;
            }
            String trimmed = text.trim();
            int at = trimmed.toLowerCase().indexOf(TRIGGER);
            if (at < 0) {
                return;
            }
            int after = at + TRIGGER.length();
            if (at > 0 && !Character.isWhitespace(trimmed.charAt(at - 1))) {
                return;
            }
            // 不强制空格：@sanr兰花怎么搞 和 @sanr 兰花怎么搞 都能触发。
            final String question = trimmed.substring(after).trim()
                    .replaceAll("^[，,：:。、~～!！?？]+", "");
            // 只抓主线程上能安全拿到的不可变数据：玩家名 + server 引用
            // 26.2 的 AuthLib 把 GameProfile.getName() 换成了 name()，
            // 用 Entity#getScoreboardName() 避免依赖 AuthLib 版本。
            final String playerName = sender.getScoreboardName();
            final MinecraftServer server = sender.level().getServer();

            // 丢给后台线程推理，主线程立刻返回
            try {
                WORKER.execute(() -> answerAsync(playerName, question, server));
            } catch (RuntimeException e) {
                int n = DROPPED.incrementAndGet();
                if (n <= 3) {
                    LOG.warn("Sanr AI 任务队列已满，丢弃问题（累计 {} 条）。玩家刷太快了。", n);
                }
            }
        });

        // 关服时优雅关闭后台线程池（最多等 2 秒）
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            WORKER.shutdown();
            try {
                if (!WORKER.awaitTermination(2, TimeUnit.SECONDS)) {
                    WORKER.shutdownNow();
                }
            } catch (InterruptedException e) {
                WORKER.shutdownNow();
                Thread.currentThread().interrupt();
            }
            LOG.info("Sanr AI 后台线程已关闭");
        });

        // 启动时只预热轻量模型；Qwen 2.4GB 权重解压很重，改为 llm开 时后台预热。
        WORKER.execute(() -> {
            LearnedModel.scores(new String[]{"刷"});
            AiModel.predict("刷铁塔咋弄");
        });

        // 如果启动后已有其他方式打开 LLM，则在服务器完全启动后再预热，避免抢开服资源。
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (LlmStore.enabled()) {
                warmQwenAsync();
            }
        });

        LOG.info("Sanr AI 已加载：本地意图模型 {} 个意图，2 条低优先级后台线程（不占主线程），Qwen 延迟预热",
                TrainingData.INTENTS.length);
    }

    /** 后台预热 Qwen；由 llm开 或服务器启动完成后调用，不占主线程。 */
    public static void warmQwenAsync() {
        WORKER.execute(() -> {
            try {
                QwenLlm.warmup();
                LOG.info("Qwen 后台预热完成");
            } catch (Exception e) {
                LOG.warn("Qwen 预热失败，首次提问会再试一次", e);
            }
        });
    }

    /** 后台线程：跑推理 + 语气包装，然后切回主线程广播。 */
    private static void answerAsync(String playerName, String question, MinecraftServer server) {
        try {
            final String styled = AnswerEngine.answer(playerName, question);
            // 切回主线程发消息（MC 的玩家/消息操作必须在主线程）
            server.execute(() -> broadcast(styled, server));
        } catch (Exception e) {
            LOG.warn("Sanr AI 后台推理失败：{}", question, e);
        }
    }

    /** 主线程：广播给全服。 */
    private static void broadcast(String styled, MinecraftServer server) {
        try {
            for (String line : styled.split("\n")) {
                Component msg = Component.literal(line);
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    p.sendSystemMessage(msg);
                }
            }
        } catch (Exception e) {
            LOG.warn("Sanr AI 广播失败", e);
        }
    }
}
