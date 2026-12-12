package com.ansanr.ai;

import de.kherud.llama.InferenceParameters;
import de.kherud.llama.LlamaModel;
import de.kherud.llama.ModelParameters;
import de.kherud.llama.args.LogFormat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** 内置 Qwen2.5-0.5B-Instruct：llama.cpp GGUF Q5_K_M 原生推理。 */
public final class QwenLlm {

    private static final String MODEL_RESOURCE = "qwen-q5.gguf";
    /** 官方 qwen2.5-0.5b-instruct-q5_k_m.gguf 的精确字节数，用于校验解压完整性。 */
    private static final long EXPECTED_MODEL_BYTES = 522_186_592L;
    private static final String MARKER_TAG = "q5-v1:" + EXPECTED_MODEL_BYTES;
    private static final int ANSWER_CACHE_MAX = 1024;
    private static final int MAX_NEW_TOKENS = 64;
    private static final long IDLE_UNLOAD_MS = Long.getLong("sanr.qwen.idleUnloadMs", 180_000L);
    private static final Map<String, String> ANSWER_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(64, 0.75f, true));
    private static final ScheduledExecutorService UNLOADER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "sanr-qwen-unloader");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });

    static {
        try {
            LlamaModel.setLogger(LogFormat.TEXT, (level, message) -> { });
        } catch (Throwable ignored) {
            // 日志关闭失败不影响推理
        }
        if (IDLE_UNLOAD_MS > 0) {
            long firstCheck = Math.max(1000L, Math.min(60_000L, IDLE_UNLOAD_MS));
            UNLOADER.scheduleWithFixedDelay(QwenLlm::unloadIfIdle, firstCheck, firstCheck, TimeUnit.MILLISECONDS);
        }
    }

    private static volatile boolean initialized;
    private static volatile long lastAccess;
    private static LlamaModel model;

    /** 后台预热：加载 GGUF 模型，避免玩家第一次提问等待。 */
    public static synchronized void warmup() {
        if (initialize()) {
            touch();
        }
    }

    /** 知识库问答：模型先做一句分析，再给结论。失败返回 null，由调用方回退。 */
    public static synchronized String ask(String question, String groundedAnswer) {
        if (TextUtil.looksLikeMath(question)) {
            return null;
        }
        String cacheKey = safe(question) + '\u0000' + safe(groundedAnswer);
        String cached = ANSWER_CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        if (!initialize()) {
            return null;
        }
        touch();

        String system = "你是Minecraft 26.2服务器问答机器人sanr。"
                + "先简短分析玩家问句，再给出结论。只能使用【资料】里的内容，不要编造机制或数值。"
                + "输出两行：分析：<一句话>\n结论：<最多80字>";
        String user = "玩家问：" + safe(question) + "\n【资料】" + safe(groundedAnswer);
        InferenceParameters params = new InferenceParameters(chatPrompt(system, user))
                .setTemperature(0f)
                .setNPredict(MAX_NEW_TOKENS)
                .setStopStrings("<|im_end|>");
        String generated = model.complete(params);
        if (generated == null || generated.isBlank()) {
            return null;
        }
        String result = "§7[本地大模型]§f\n" + polish(generated);
        ANSWER_CACHE.put(cacheKey, result);
        while (ANSWER_CACHE.size() > ANSWER_CACHE_MAX) {
            String oldest = ANSWER_CACHE.keySet().iterator().next();
            ANSWER_CACHE.remove(oldest);
        }
        return result;
    }

    /** 空闲后关闭模型，释放约 500MB 内存；缓存保留。 */
    private static synchronized void unloadIfIdle() {
        if (IDLE_UNLOAD_MS <= 0 || model == null) {
            return;
        }
        if (System.currentTimeMillis() - lastAccess < IDLE_UNLOAD_MS) {
            return;
        }
        try {
            model.close();
        } catch (Exception ignored) {
            // 关闭失败也置空，下次重建
        }
        model = null;
        initialized = false;
    }

    private static void touch() {
        lastAccess = System.currentTimeMillis();
    }

    private static synchronized boolean initialize() {
        if (initialized) {
            return model != null;
        }
        initialized = true;
        try {
            Path gguf = ensureModel();
            int cores = Runtime.getRuntime().availableProcessors();
            ModelParameters params = new ModelParameters()
                    .setModelFilePath(gguf.toAbsolutePath().toString())
                    .setNThreads(Math.max(1, Math.min(8, cores - 1)))
                    .setNCtx(1024)
                    .setUseMmap(true)
                    .setUseMlock(false);
            model = new LlamaModel(params);
            lastAccess = System.currentTimeMillis();
            return true;
        } catch (Throwable t) {
            model = null;
            initialized = false;
            return false;
        }
    }

    private static Path ensureModel() throws Exception {
        Path dir = Paths.get(System.getProperty("java.io.tmpdir"), "sanr-qwen-q5-v1");
        Path marker = dir.resolve(".ok");
        Path gguf = dir.resolve(MODEL_RESOURCE);
        // 标记存在且 GGUF 字节数精确匹配才复用，防止半写/损坏文件被当作有效模型。
        if (Files.isRegularFile(marker) && Files.isRegularFile(gguf)
                && Files.size(gguf) == EXPECTED_MODEL_BYTES) {
            String tag = new String(Files.readAllBytes(marker), StandardCharsets.UTF_8);
            // 兼容旧标记 "q5-v1"：只要字节数正确就复用，避免重复解压 522MB。
            if (MARKER_TAG.equals(tag) || "q5-v1".equals(tag)) {
                return gguf;
            }
        }
        Files.createDirectories(dir);
        copyResource(MODEL_RESOURCE, gguf);
        long actual = Files.size(gguf);
        if (actual != EXPECTED_MODEL_BYTES) {
            throw new IllegalStateException("GGUF size mismatch: " + actual + " != " + EXPECTED_MODEL_BYTES);
        }
        Files.write(marker, MARKER_TAG.getBytes(StandardCharsets.UTF_8));
        return gguf;
    }

    private static void copyResource(String name, Path dest) throws Exception {
        try (InputStream in = QwenLlm.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource: " + name);
            }
            Files.copy(in, dest, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String chatPrompt(String system, String user) {
        return "<|im_start|>system\n" + system + "<|im_end|>\n"
                + "<|im_start|>user\n" + user + "<|im_end|>\n"
                + "<|im_start|>assistant\n";
    }

    private static String safe(String s) {
        return s == null ? "" : s.replace("§", "").trim();
    }

    private static String polish(String text) {
        String t = text.replace("\r", "").trim();
        int i = t.indexOf("结论：");
        if (i >= 0) {
            t = t.substring(i);
        }
        t = t.replaceFirst("^(结论：\\s*)+", "结论：")
                .replace("最多80字：", "")
                .replace("最多80字", "");
        if (t.length() > 180) {
            t = t.substring(0, 180) + "…";
        }
        return t;
    }

    private QwenLlm() {
    }
}
