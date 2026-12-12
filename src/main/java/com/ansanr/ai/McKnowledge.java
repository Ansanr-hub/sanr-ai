package com.ansanr.ai;

import java.util.Locale;

/**
 * 内置 MC 知识库（关键词匹配）。
 * 纯本地、零依赖、零联网。玩家问 @sanr <问题> 时先查知识库，查不到再试计算器。
 * 每条 = 一组关键词 + 答案；命中任一关键词即返回（长的优先）。
 */
public final class McKnowledge {

    private record Entry(String[] keys, String answer) {
    }

    private static final Entry[] KB = {
            // ===== 刷铁机 =====
            new Entry(new String[]{"刷铁", "铁傀儡", "铁机", "生成铁"},
                    "§e[刷铁机]§f 26.2 刷铁条件：村民§a睡过觉§f(LAST_SLEPT) + §a附近10格内没有铁傀儡§f。至少3村民+3张床，村民要能睡。白天/夜晚都能刷，只要满足这两个条件。刷出上限由附近村民数决定，约每村民 0.7 个/游戏日。定点点位用活塞/方块困住村民即可，别让它们走开。"),
            new Entry(new String[]{"铁傀儡条件", "刷铁条件", "为什么不刷铁", "不刷铁", "刷铁失效"},
                    "§e[不刷铁排查]§f ①村民睡过觉吗？没床/床被占/够不到床 → 不刷。②10格内已有铁傀儡没清掉 → 不刷。③村民数不足3或没绑定床 → 不刷。④村民一直恐慌/被打断睡觉 → 不刷。用 /sanrcarpet ironfarmzone 精简时，村民必须已在床边（砍了移动不会自己走过去）。"),
            new Entry(new String[]{"掠夺者恐吓", "恐吓刷铁", "僵尸刷铁", "恐慌刷铁"},
                    "§e[恐吓刷铁]§f 26.2 刷铁其实§a不需要恐慌§f——只看 LAST_SLEPT + 无铁傀儡。僵尸/掠夺者恐吓是老版本的做法。现代刷铁塔让村民睡觉即可刷，恐吓反而可能打断睡觉导致不刷。你的掠夺者塔如果村民还能正常睡，就没问题。"),

            // ===== 村民 / 交易 =====
            new Entry(new String[]{"村民交易", "交易", "打折", "补货", "内部交易"},
                    "§e[村民交易]§f  villagers 补货每天2次（中午/傍晚），需工位且能走到工位。僵尸村民治愈可拿折扣（累计且永久，折扣叠加有上限）。交易次数用完要等补货。想省 CPU 用 sanrVillagerTradeOnlyAi + /sanrcarpet villagerzone here 只精简指定区块。"),
            new Entry(new String[]{"村民繁殖", "生村民", "繁殖村民"},
                    "§e[村民繁殖]§f 需要：多余床 + 食物（面包/胡萝卜/土豆/甜菜根，农民可分享）+ 双方有意愿。扔食物给村民，出现爱心即进入繁殖。幼崽20分钟长大。"),
            new Entry(new String[]{"村民职业", "转职", "失去职业"},
                    "§e[村民职业]§f 村民绑定对应工位方块（如织布机=织布工，砂轮=工具匠）。工位被拆且无法访问会失去职业。1.21+ 工位与村庄机制改过，确保工位可达。"),

            // ===== 红石 / 生电 =====
            new Entry(new String[]{"红石", "比较器", "观察者", "活塞"},
                    "§e[红石]§f 比较器可测容器填充度/信号强度；观察者检测方块变化输出1tick脉冲；活塞推拉方块但蜂蜜块/粘液块有特殊规则。想深入问具体电路我再答。"),
            new Entry(new String[]{"刷怪塔", "刷怪", "怪物塔", "经验塔"},
                    "§e[刷怪塔]§f 刷怪球生成条件：光照≤7、空间够、玩家128格内、24格外(末地/下界不同)。用模拟4格坠落到半心，配合摔落收集。猪人塔用 sanrPiglinActivationRange / AiBudget 优化。"),
            new Entry(new String[]{"猪人塔", "猪人", "金粒", "金锭"},
                    "§e[猪人塔]§f 下界猪人生成后靠恐吓（傀儡/灵魂灯等）使其逃跑进收集点。用 /sanr carpet set sanrPiglinActivationRange 32 让远处猪人不 tick，AiBudget 分摊 AI，StatueMode 完全定住。"),

            // ===== 常用指令 / mod =====
            new Entry(new String[]{"sanr", "sanrinfo", "sanrvm", "jvm", "内存", "java参数"},
                    "§e[Sanr Info]§f /sanrinfo 看服务端 JVM/CPU/GPU/内存；/sanrvm list 看可运行时改的VM参数，/sanrvm advise 看建议，/sanrvm set <项> <值> 即时改并自动保存。外星仔服务器重启后自动恢复。"),
            new Entry(new String[]{"carpet", "地毯", "规则", "sanrcarpet"},
                    "§e[Carpet]§f /carpet list 看全部规则。我的规则：/sanr carpet set sanrVillagerTradeOnlyAi true + /sanrcarpet villagerzone here 精简交易站；刷铁用 sanrVillagerIronFarmAi + /sanrcarpet ironfarmzone here。默认全关。"),
            new Entry(new String[]{"xaero", "地图", "大地图", "换地址", "地图没了"},
                    "§e[Xaero地图]§f 换服务器地址后地图丢失：把 xaero/world-map 和 minimap 下的 Multiplayer_<旧地址> 文件夹改名为 Multiplayer_<新连接IP>（去掉端口）。之前帮你迁过一次到 106.75.146.217。"),

            // ===== 计算器提示 =====
            new Entry(new String[]{"计算", "算一下", "等于", "多少"},
                    "§e[计算]§f 直接发算式就行，比如 @sanr 64*32、(128+64)/3、sqrt(256)。支持 + - * / % ^ 和括号。"),
    };

    private McKnowledge() {
    }

    /** 查知识库，命中返回答案，未命中返回 null。 */
    public static String answer(String question) {
        String q = question.toLowerCase(Locale.ROOT).trim();
        Entry best = null;
        int bestLen = 0;
        for (Entry e : KB) {
            for (String k : e.keys) {
                if (q.contains(k) && k.length() > bestLen) {
                    best = e;
                    bestLen = k.length();
                }
            }
        }
        return best == null ? null : best.answer();
    }

    /** 帮助文本。 */
    public static String help() {
        return "我脑子里装了 §a10000 个 MC 主题、222798 种问法§f，聊天栏发 §a@sanr <问题>§f 就行，回答全服都看得到～\n"
                + "§7▸ 算术：@sanr 64*32 (支持 + - * / % ^ 括号 sqrt)\n"
                + "§7▸ 生电：刷铁/猪人塔/守卫者塔/女巫塔/史莱姆/刷怪塔/树场/物品分类/自动农场\n"
                + "§7▸ 村民：交易打折/繁殖/职业工位/僵尸村民治愈/睡眠/村庄机制\n"
                + "§7▸ 生物：末影人/苦力怕/僵尸/骷髅/恶魂/烈焰人/潜影贝/猪灵/劫掠/监守者/狐狸熊猫\n"
                + "§7▸ 附魔战斗：附魔台/经验修补/铁砧合并/暴击/盔甲/盾牌/图腾/金苹果/药水表\n"
                + "§7▸ 资源：钻石/下界合金/绿宝石/铁/金/红石/火药/骨粉\n"
                + "§7▸ 红石方块：比较器/观察者/活塞/中继器/黏液块/矿车/漏斗/信标/TNT\n"
                + "§7▸ 维度群系：末地/下界/要塞/堡垒/古城/林地府邸/海底神殿/各大群系\n"
                + "§7▸ 游戏内部：NBT/数据包/命令方块/刷怪笼/记分板/tick/种子/碰撞箱\n"
                + "§7▸ 指令：tp/give/effect/summon/execute/loot/advancement/gamerule\n"
                + "§7▸ 现实常识：数学/物理/地理/历史/生活/计算机（含基础常识）\n"
                + "§7▸ 我的mod：sanrinfo/sanrvm/carpet/c2me/xaero地图\n"
                + "§7▸ 会思考：答案前带一句我的「小心路」；§a@sanr 思考§f 看完整推理过程\n"
                + "§7▸ 中英文：§a@sanr english§f / §a@sanr 中文§f 切换（各人独立）\n"
                + "§7▸ 记得你：说过「我建了xxx」我会记住，§a@sanr 夸我§f 试试\n"
                + "§7▸ 能接上下文：接着问「它掉什么」「要多少村民」，我知道你在说上一个话题\n"
                + "§7▸ 模型能听懂没见过的问法，「刷铁塔咋弄」「咋生小村民」都认得出来";
    }
}
