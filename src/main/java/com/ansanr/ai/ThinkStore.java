package com.ansanr.ai;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 每个玩家是否关闭「思考过程」前缀（默认开启）。 */
public final class ThinkStore {

    private static final Set<String> OFF = ConcurrentHashMap.newKeySet();

    public static boolean isOff(String player) {
        return player != null && OFF.contains(player);
    }

    public static void set(String player, boolean off) {
        if (player == null) {
            return;
        }
        if (off) {
            OFF.add(player);
        } else {
            OFF.remove(player);
        }
    }

    public static void clear() {
        OFF.clear();
    }

    private ThinkStore() {
    }
}
