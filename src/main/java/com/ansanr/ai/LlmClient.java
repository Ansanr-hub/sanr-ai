package com.ansanr.ai;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 可选本地小 LLM 接入：走 Ollama 的本地 HTTP 接口，零第三方 jar。
 * 服务端没装/没开 Ollama 时返回 null，AnswerEngine 自动回退确定性答案。
 */
public final class LlmClient {

    /** LLM 的结构化思考结果：选中的意图 + 一句话理由。 */
    public record Thought(String intentId, String why) {
    }

    private static final String ENDPOINT = "http://127.0.0.1:11434/api/generate";
    private static final String MODEL = System.getProperty("sanr.llm.model", "qwen2.5:0.5b");
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(800)).build();
    private static final Pattern RESPONSE = Pattern.compile("\"response\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");

    /** 成功返回小模型答案；失败/超时返回 null。只在后台线程调用。 */
    public static String ask(String question, String groundedAnswer) {
        if (!LlmStore.enabled()) {
            return null;
        }
        String local = QwenLlm.ask(question, groundedAnswer);
        if (local != null) {
            return local;
        }
        String prompt = "你是我的世界26.2服务器问答机器人sanr。玩家问：" + question
                + "\n已知资料：" + groundedAnswer
                + "\n请据此用中文口语化回答，最多150字；资料没说的内容不要编，不确定就说不确定。";
        String body = "{\"model\":\"" + json(MODEL) + "\",\"prompt\":\"" + json(prompt)
                + "\",\"stream\":false}";
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(ENDPOINT))
                    .timeout(Duration.ofSeconds(4))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                return null;
            }
            Matcher m = RESPONSE.matcher(res.body());
            if (!m.find()) {
                return null;
            }
            String text = unescape(m.group(1)).trim();
            if (text.isEmpty() || text.length() > 400) {
                return null;
            }
            return "§7[本地小模型]§f\n" + text;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 让本地小模型在候选答案里做选择题并给出理由。
     * 只返回 intentId 和理由，答案仍由内置知识库给出，避免模型编造机制。
     */
    public static Thought think(String question, java.util.List<AiModel.Prediction> candidates) {
        if (!LlmStore.enabled() || candidates == null || candidates.isEmpty()) {
            return null;
        }
        // 内置 Qwen 只跑一次 ask（答案里已带分析），这里避免同一问题重复推理。
        // 候选选择仍保留给外部 Ollama 通道，未配置时直接返回 null 走内置知识库。
        StringBuilder opts = new StringBuilder();
        int n = 0;
        for (AiModel.Prediction p : candidates) {
            if (p.intentId() == null || ++n > 5) {
                continue;
            }
            String ans = AiModel.answerOf(p.intentId());
            if (ans == null) {
                continue;
            }
            ans = ans.replace("§", "").replace("\n", " ");
            opts.append(n).append(". ID=").append(p.intentId())
                    .append(" | 资料=").append(ans.substring(0, Math.min(90, ans.length()))).append("\n");
        }
        if (opts.length() == 0) {
            return null;
        }
        String prompt = "你是Minecraft 26.2问答助手。玩家问：" + question
                + "\n下面是候选资料，每条有ID和资料摘要。请只选一条最匹配的ID，用一句话说明为什么，不要编造资料外内容。\n"
                + opts
                + "\n严格按两行输出：\nINTENT: <ID或NONE>\nWHY: <一句话理由>";
        String body = "{\"model\":\"" + json(MODEL) + "\",\"prompt\":\"" + json(prompt)
                + "\",\"stream\":false}";
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(ENDPOINT))
                    .timeout(Duration.ofSeconds(4))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                return null;
            }
            java.util.regex.Matcher m = RESPONSE.matcher(res.body());
            if (!m.find()) {
                return null;
            }
            String text = unescape(m.group(1)).trim();
            java.util.regex.Matcher im = java.util.regex.Pattern
                    .compile("INTENT:////s*([^////s]+)").matcher(text);
            java.util.regex.Matcher wm = java.util.regex.Pattern
                    .compile("WHY:////s*(.+)").matcher(text);
            if (!im.find()) {
                return null;
            }
            String id = im.group(1).trim();
            String why = wm.find() ? wm.group(1).trim() : "大模型判断更匹配这个知识点。";
            if ("NONE".equalsIgnoreCase(id) || AiModel.answerOf(id) == null) {
                return null;
            }
            return new Thought(id, why);
        } catch (Exception e) {
            return null;
        }
    }

    private static String json(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }

    private static String unescape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                b.append(n == 'n' ? '\n' : n == 'r' ? '\r' : n == 't' ? '\t' : n);
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    private LlmClient() {
    }
}
