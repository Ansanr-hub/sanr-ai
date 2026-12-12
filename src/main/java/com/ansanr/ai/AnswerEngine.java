package com.ansanr.ai;

import java.util.Locale;

/**
 * 回答引擎（零依赖，可独立测试）：
 * 元指令(思考/语言/夸奖) → 闲聊 → 计算器 → 上下文消歧 → 意图模型 → 兜底。
 * 支持中英文切换、思考过程查看、玩家成就记忆。
 */
public final class AnswerEngine {

    public record Reply(String text, boolean usedContext, String topic, String intentId,
                        double score, boolean isMath, boolean isMiss, boolean isChitchat) {
        // 便捷构造（老调用方式）
        Reply(String text, boolean usedContext, String topic) {
            this(text, usedContext, topic, null, 0, false, false, false);
        }
    }

    /** 原始答案（无上下文，供旧测试用）。 */
    public static String respond(String question) {
        return reply(null, question).text();
    }

    /** 完整回复入口：元指令 + 语言分支 + 思考展示 + 语气包装。 */
    public static String answer(String player, String question) {
        if (question == null) {
            question = "";
        }
        String q = question.trim();

        // === 元指令 1：思考过程 ===
        if (q.equals("思考") || q.equals("看看思考") || q.equals("怎么想的")
                || q.equalsIgnoreCase("think") || q.equalsIgnoreCase("trace")) {
            return traceView(player);
        }
        // === 元指令 1b：思考前缀开关（按玩家独立） ===
        String low = q.toLowerCase(java.util.Locale.ROOT);
        if (low.equals("关思考") || low.equals("思考关") || low.equals("关闭思考")
                || low.equals("think off") || low.equals("thinking off") || low.equals("hide think")) {
            ThinkStore.set(player, true);
            return "§7[设置]§f 已关掉思考前缀，之后只给你干干净净的答案～ 想看思考发 §a@sanr 开思考§f。";
        }
        if (low.equals("开思考") || low.equals("思考开") || low.equals("开启思考")
                || low.equals("think on") || low.equals("thinking on") || low.equals("show think")) {
            ThinkStore.set(player, false);
            return "§7[设置]§f 思考前缀已打开。想关掉发 §a@sanr 关思考§f。";
        }

        // === 元指令 1c：内置 Qwen2.5 开关 ===
        if (low.equals("llm开") || low.equals("开启llm") || low.equals("llm on")) {
            LlmStore.set(true);
            SanrAi.warmQwenAsync();
            return "§7[设置]§f 内置 Qwen2.5 已打开，正在后台预热。首次回答可能稍慢；失败会自动回退内置知识。";
        }
        if (low.equals("llm关") || low.equals("关闭llm") || low.equals("llm off")) {
            LlmStore.set(false);
            return "§7[设置]§f 本地小模型已关闭，回到内置知识回答。";
        }

        // === 元指令 2：语言切换 ===
        String langMsg = LangStore.toggle(player, q);
        if (langMsg != null) {
            return langMsg;
        }
        boolean en = LangStore.get(player) == LangStore.Lang.EN;

        // === 元指令 3：夸我 ===
        if (PraiseStore.isPraiseRequest(q)) {
            return praise(player, en);
        }
        // === 成就记忆：玩家说"我建了xxx" ===
        String deed = PraiseStore.detectDeed(q);
        if (deed != null) {
            PraiseStore.remember(player, deed);
        }

        Reply r = reply(player, question);
        // 所有普通问答都走 Qwen；数学、闲聊、没匹配上的问题不调用模型。
        if (LlmStore.enabled() && !r.isMath() && !r.isChitchat() && !r.isMiss()) {
            String llm = LlmClient.ask(question, r.text());
            if (llm != null) {
                r = new Reply(llm, r.usedContext(), r.topic(), r.intentId(), r.score(),
                        false, false, false);
            }
        }
        AiModel.Prediction pred = AiModel.predict(question);
        AiModel.Diagnostics diag = AiModel.diagnose(question, pred.intentId());

        // 记录思考轨迹
        try {
            AiModel.Explain ex = AiModel.explain(question);
            String preview = r.text().replace("§", "").replace("\n", " ");
            TraceStore.record(player, new TraceStore.Trace(
                    question, ex.normalized(), ex.tokens(), diag.matchedWords(),
                    pred.intentId(), pred.score(), AiModel.THRESHOLD, diag.candidates(),
                    r.usedContext(), r.topic(),
                    preview.length() > 60 ? preview.substring(0, 60) : preview));
        } catch (Exception ignored) {
            // 轨迹失败不影响回答
        }

        if (en) {
            return englishAnswer(player, question, r, diag, pred);
        }
        return chineseAnswer(player, question, r, diag, pred);
    }

    /** 中文回复：思考前缀 + 中文语气。 */
    private static String chineseAnswer(String player, String question, Reply r,
                                        AiModel.Diagnostics diag, AiModel.Prediction pred) {
        String thought = ThinkStore.isOff(player)
                ? r.text() : Thinking.decorate(r.text(), question, r.intentId(), diag);
        String out = Tone.wrap(player, thought, question, r.usedContext() ? r.topic() : null);
        // 偶尔夸一句玩家之前做的事（每 8 次里约 1 次，且当前是正常回答）
        if (!r.isMiss() && !r.isChitchat() && player != null
                && (Math.floorMod(question.hashCode(), 8) == 0)) {
            String praise = praiseLine(player, false);
            if (praise != null) {
                out += "\n" + praise;
            }
        }
        return out;
    }

    /** 英文回复：英文答案 + 英文思考 + 英文语气。 */
    private static String englishAnswer(String player, String question, Reply r,
                                        AiModel.Diagnostics diag, AiModel.Prediction pred) {
        String raw = r.text();
        // 用英文答案替换中文答案（如果有译文）
        if (!raw.contains("[本地小模型]") && !r.isMath() && !r.isMiss()
                && !r.isChitchat() && r.intentId() != null) {
            String en = EnAnswers.get(r.intentId());
            if (en != null) {
                raw = en;
            } else {
                raw = "§7(Chinese answer—English translation not available yet)§f\n" + raw;
            }
        } else if (r.isChitchat()) {
            raw = EnTone.CHITCHAT_REPLY;
        } else if (r.isMiss()) {
            raw = EnTone.fallback(question, pred.intentId(), pred.score());
        }
        String keys = ThinkStore.isOff(player) || diag.matchedWords().length == 0
                ? "" : String.join(", ", diag.matchedWords());
        return EnTone.wrap(player, raw, question, keys, enIntentName(r.intentId()),
                r.isMath(), r.isMiss(), r.isChitchat(), r.usedContext() ? r.topic() : null);
    }

    /** 思考过程查看（中文为主，英文模式给英文标题）。 */
    private static String traceView(String player) {
        boolean en = LangStore.get(player) == LangStore.Lang.EN;
        TraceStore.Trace t = TraceStore.last(player);
        if (t == null) {
            return en
                    ? "§7[Thinking]§f Ask me something first with §a@sanr <question>§f, then §a@sanr think§f."
                    : "§7[思考过程]§f 你还没问过问题呢，先 §a@sanr <问题>§f 问一个，再发 §a@sanr 思考§f 我给你看怎么想的～";
        }
        StringBuilder b = new StringBuilder();
        if (en) {
            b.append("§7[Thinking]§f Your question: §e\"").append(t.question()).append("\"§f\n");
            b.append("§8① Normalized: §7").append(t.normalized()).append("\n");
            b.append("§8② Tokens: §7").append(String.join(" / ", t.tokens())).append("\n");
            b.append("§8③ Matched: §a").append(t.matchedWords().length == 0 ? "(none)" : String.join(" / ", t.matchedWords())).append("\n");
            b.append("§8④ Candidates: §7").append(t.candidates()).append("\n");
            b.append("§8⑤ Verdict: §e").append(t.intentId() == null ? "no match" : t.intentId())
                    .append("§f conf §a").append(String.format("%.1f%%", t.score() * 100))
                    .append("§f (threshold ").append(String.format("%.0f%%", t.threshold() * 100)).append(")\n");
            if (t.usedContext()) {
                b.append("§8⑥ Context: §7used §e").append(t.contextTopic()).append("\n");
            }
            b.append("§8⑦ Answer: §7").append(t.answerPreview() == null ? "" : t.answerPreview());
            String reasonEn = QueryUnderstanding.lastTrace();
            if (reasonEn != null) {
                b.append("\n§8⑧ Translate: §7").append(reasonEn);
            }
            String llmEn = LlmStore.takeThought();
            if (llmEn != null) {
                b.append("\n§8⑨ LLM thinking: §7").append(llmEn);
            }
        } else {
            b.append("§7[思考过程]§f 你刚才问的 §e「").append(t.question()).append("」§f\n");
            b.append("§8① 归一化：§7").append(t.normalized()).append("\n");
            b.append("§8② 分词：§7").append(String.join(" / ", t.tokens())).append("\n");
            b.append("§8③ 命中词：§a").append(t.matchedWords().length == 0 ? "（无）" : String.join(" / ", t.matchedWords())).append("\n");
            b.append("§8④ 候选意图数：§7").append(t.candidates()).append(" 个\n");
            b.append("§8⑤ 判定：§e").append(t.intentId() == null ? "没匹配上" : t.intentId())
                    .append("§f 把握 §a").append(String.format("%.1f%%", t.score() * 100))
                    .append("§f (阈值 ").append(String.format("%.0f%%", t.threshold() * 100)).append(")\n");
            if (t.usedContext()) {
                b.append("§8⑥ 用了上下文：§7接「").append(t.contextTopic()).append("」\n");
            }
            b.append("§8⑦ 回答摘要：§7").append(t.answerPreview() == null ? "" : t.answerPreview());
            String reason = QueryUnderstanding.lastTrace();
            if (reason != null) {
                b.append("\n§8⑧ 转译推理：§7").append(reason);
            }
            String llm = LlmStore.takeThought();
            if (llm != null) {
                b.append("\n§8⑨ 大模型思考：§7").append(llm);
            }
        }
        return b.toString();
    }

    /** 生成原始答案（带上下文，语言无关）。 */
    public static Reply reply(String player, String question) {
        if (question == null || question.isEmpty()) {
            return new Reply(McKnowledge.help(), false, null, "help", 1, false, false, false);
        }
        // 0a) 中文帮助别名
        String low = question == null ? "" : question.toLowerCase(Locale.ROOT).trim();
        if (low.equals("帮助") || low.equals("help") || low.equals("菜单")) {
            return new Reply(McKnowledge.help(), false, null, "help", 1, false, false, false);
        }
        // 0b) 闲聊
        if (TextUtil.isChitchat(question)) {
            return new Reply(TextUtil.chitchatReply(question), false, null, null, 0, false, false, true);
        }
        // 1) 算式（含中文"加减乘除"）
        if (TextUtil.looksLikeMath(question)) {
            try {
                double v = Calculator.eval(question);
                return new Reply("§7" + question + "§f §a= §f§a" + Calculator.format(v) + "§f",
                        false, null, null, 1, true, false, false);
            } catch (IllegalArgumentException ignored) {
                // 落到模型
            }
        }

        AiModel.Prediction pred = AiModel.predict(question);
        // 可选大模型思考：低把握时让本地 LLM 在候选资料里做选择题，答案仍用内置知识。
        if (LlmStore.enabled() && pred.score() < Config.THRESHOLD) {
            LlmClient.Thought thought = LlmClient.think(question, AiModel.topCandidates(question));
            if (thought != null && AiModel.answerOf(thought.intentId()) != null) {
                pred = new AiModel.Prediction(thought.intentId(), Math.max(0.45, pred.score()));
                LlmStore.setThought("大模型选择 " + thought.intentId() + "：" + thought.why());
            }
        }
        // 同一玩家的「读上轮 → 写本轮」必须原子，否则并发下相同问法会拿到不同上下文。
        synchronized (ContextStore.class) {
            ContextStore.Turn last = ContextStore.last(player);
            String topic = last == null ? null : ContextResolver.topicOf(last.question(), last.intentId());
            boolean usedContext = false;
            // 用补全后的完整问题写回上下文，下一轮才能继续沿用同一个范围。
            String remembered = question;

            if (last != null && last.intentId() != null) {
                if (ContextResolver.isReferential(question)
                        || ContextResolver.isFollowUp(question)) {
                    // 2a) 指代/追问："它掉什么""还要我干xxx吗" → 沿用上一轮意图
                    String answer = AiModel.answerOf(last.intentId());
                    if (answer != null && !"help".equals(last.intentId())) {
                        ContextStore.record(player, last.question(), last.intentId(), answer);
                        return new Reply(answer, true, topic, last.intentId(), 1, false, false, false);
                    }
                } else if (ContextResolver.isTopicContinuation(question)
                        && !ContextResolver.domainOf(last.question()).isEmpty()) {
                    // 2b) 换话题追问："mc的群系是什么" → "生物呢" → "mc的生物有哪些"
                    String merged = ContextResolver.continueTopic(last.question(), question);
                    AiModel.Prediction withCtx = AiModel.predict(merged);
                    // 有范围前缀时优先沿用范围，不跟裸问法的分数硬比。
                    if (withCtx.score() >= Config.ELLIPSIS_MIN) {
                        pred = withCtx;
                        usedContext = true;
                        remembered = merged;
                    }
                } else if (ContextResolver.looksElliptical(question)
                        && pred.score() >= Config.ELLIPSIS_MIN) {
                    // 2b) 省略补全
                    String merged = last.question() + " " + question;
                    AiModel.Prediction withCtx = AiModel.predict(merged);
                    if (last.intentId().equals(withCtx.intentId())) {
                        // 裸问法已能确定答案时，接上文也算用了上下文。
                        pred = withCtx;
                        usedContext = true;
                        remembered = merged;
                    }
                }
            }

            // 3) 残缺语义理解：语义不明时给引导
            if (ContextResolver.isVague(question) && last == null) {
                return new Reply(vagueReply(), false, null, null, 0, false, true, false);
            }

            // 4) 意图模型
            if (pred.score() >= AiModel.THRESHOLD) {
                String id = pred.intentId();
                if ("help".equals(id)) {
                    return new Reply(McKnowledge.help(), false, null, id, pred.score(), false, false, false);
                }
                String answer = AiModel.answerOf(id);
                if (answer != null) {
                    ContextStore.record(player, remembered, id, answer);
                    return new Reply(answer, usedContext, usedContext ? topic : null,
                            id, pred.score(), false, false, false);
                }
            }
        }

        // 5) 兜底
        String guess = pred.intentId() == null ? "?" : pred.intentId();
        return new Reply("没太懂 §7「" + question + "」§f（猜你想问的是 " + guess
                + "，把握 " + String.format("%.0f%%", pred.score() * 100) + "）\n"
                + "发 §a@sanr 帮助§f 看我能答什么。",
                false, null, guess, pred.score(), false, true, false);
    }

    /** "还要我干xxx吗" 追问式引导（当没有上下文时）。 */
    private static String vagueReply() {
        return "这个问题有点模糊，我拿不准你想问啥 §7(挠头)§f\n"
                + "试试说具体点，比如：§a刷铁塔要多少村民§f、§a末影龙怎么打§f、§a1+1等于几§f。\n"
                + "或者发 §a@sanr 帮助§f 看我都会啥。";
    }

    /** 夸奖回复。 */
    private static String praise(String player, boolean en) {
        if (en) {
            String d = recentDeedText(player);
            String base = d == null
                    ? "You're doing great! Keep exploring and building — I'm rooting for you! §7(?)§f"
                    : (d == null || d.matches(".*[\\u4e00-\\u9fff].*")
                        ? "You're doing great! Keep exploring and building — I'm rooting for you!"
                        : "Hey, I still remember you " + d + "! That's seriously impressive — nice work!");
            return "§b[" + (player == null ? "Player" : player) + "]§f " + base;
        }
        return "§b[" + (player == null ? "玩家" : player) + "]§f " + praiseLine(player, true);
    }

    /** 中文夸奖句（带成就记忆时用）。 */
    private static String praiseLine(String player, boolean explicit) {
        String d = recentDeedText(player);
        String[] generic = {
                "你这波操作可以啊，继续冲！",
                "厉害了，我都记着呢～",
                "学霸本霸，服了服了！",
        };
        String line = d == null
                ? generic[Math.floorMod((player == null ? "" : player).hashCode(), generic.length)]
                : "还记得" + d + "，是真滴强！";
        if (explicit) {
            return "嘿嘿，你自己说要夸的——" + line;
        }
        return "§7(顺嘴一提：" + line + ")§f";
    }

    private static String recentDeedText(String player) {
        PraiseStore.Deed d = PraiseStore.recent(player);
        if (d == null) {
            return null;
        }
        String t = d.text();
        // 去掉"我"开头，变成"你建了刷铁塔"
        if (t.startsWith("我")) {
            t = "你" + t.substring(1);
        }
        return t.length() > 24 ? t.substring(0, 24) : t;
    }

    /** 英文意图名（思考展示用）。 */
    private static String enIntentName(String id) {
        if (id == null) return "this topic";
        String s = id.toLowerCase();
        if (s.contains("iron")) return "iron farm";
        if (s.contains("villager") || s.contains("breed")) return "villagers";
        if (s.contains("redstone") || s.contains("piston")) return "redstone";
        if (s.contains("ender") || s.contains("dragon")) return "the End";
        if (s.contains("nether")) return "the Nether";
        if (s.contains("biome")) return "biomes";
        if (s.contains("command") || s.contains("nbt")) return "commands";
        if (s.contains("real")) return "general knowledge";
        return "this topic";
    }

    private AnswerEngine() {
    }
}
