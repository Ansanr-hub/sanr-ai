package com.ansanr.ai;

/**
 * 英文语气层：英文模式下的开场白、思考、兜底、结尾。
 */
public final class EnTone {

    private static final String[] OPEN = {
            "§b[{P}]§f Ooh, I know this one! ",
            "§b[{P}]§f Good question—here's the deal: ",
            "§b[{P}]§f Let me think... got it: ",
            "§b[{P}]§f Ah, this one I've got: ",
    };
    private static final String[] MATH_OPEN = {
            "§b[{P}]§f Easy math: ",
            "§b[{P}]§f Let me calculate: ",
    };
    private static final String[] MISS_OPEN = {
            "§b[{P}]§f Hmm, I'm not sure about that... ",
            "§b[{P}]§f That one's beyond me. ",
    };
    private static final String[] THINK = {
            "§7(thinking: {K} → looks like {I}...)§f\n",
            "§7(let me reason: {K} points to {I}...)§f\n",
    };

    /** 英文包装（含思考前缀）。 */
    public static String wrap(String player, String raw, String question, String matchedKeys,
                              String intentName, boolean isMath, boolean isMiss,
                              boolean isChitchat, String contextTopic) {
        int h = question == null ? 0 : question.hashCode();
        if (isChitchat) {
            return "§b[sanr]§f " + (player == null ? "" : "@" + player + " ") + raw;
        }
        String[] open = isMath ? MATH_OPEN : isMiss ? MISS_OPEN : OPEN;
        String head = open[Math.floorMod(h, open.length)].replace("{P}", "sanr");
        head = head.replace("§b[sanr]§f ", "§b[sanr]§f @" + (player == null ? "Player" : player) + " ");
        String body = raw;
        if (!isMath && !isMiss && matchedKeys != null && !matchedKeys.isEmpty()) {
            String t = THINK[Math.floorMod(h, THINK.length)]
                    .replace("{K}", matchedKeys)
                    .replace("{I}", intentName == null ? "this topic" : intentName);
            body = t + body;
        }
        if (contextTopic != null && !contextTopic.isEmpty()) {
            head = "§b[sanr]§f @" + (player == null ? "Player" : player) + " Following up on §e" + contextTopic + "§f: ";
        }
        return head + body;
    }

    /** 兜底（英文）。 */
    public static String fallback(String question, String guess, double score) {
        return "Didn't quite get §7\"" + question + "\"§f (best guess: "
                + (guess == null ? "?" : guess) + ", " + String.format("%.0f%%", score * 100)
                + " confidence).\nTry §a@sanr help§f for topics.";
    }

    /** 闲聊回复（英文）。 */
    public static final String CHITCHAT_REPLY =
            "Hey, I'm a Q&A bot—not much of a chatter! Ask me about Minecraft or math :)";

    private EnTone() {
    }
}
