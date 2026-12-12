package com.ansanr.ai;

import java.util.HashMap;
import java.util.Map;

/**
 * 高频意图的英文答案。英文模式下优先取这里的译文，
 * 没收录的意图自动显示中文答案 + 英文提示（"Answer available in Chinese only"）。
 */
public final class EnAnswers {

    private static final Map<String, String> M = new HashMap<>();

    static {
        // ===== 刷铁 / 村民 =====
        M.put("ironfarm", "26.2 iron farm: villagers must have §aslept§f (LAST_SLEPT) and there must be §ano iron golem within 10 blocks§f. Need at least 3 villagers + 3 beds. Works day or night. Trap villagers by their beds.");
        M.put("ironfarm_debug", "No iron? Check: ① did villagers sleep? ② iron golem within 10 blocks? ③ fewer than 3 villagers or beds? ④ villagers panicking? Use /sanrcarpet ironfarmzone.");
        M.put("breed", "Villagers breed with: spare beds + food (bread/carrots/potatoes/beetroot) + willingness. Throw food at them; hearts mean they're breeding. Babies grow in 20 minutes.");
        M.put("zombie_cure", "Throw a §aweakness potion§f at a zombie villager, then feed a §agolden apple§f. Wait ~2 minutes. Cured villagers give permanent trading discounts.");
        M.put("villager_bed", "Villagers find their own bed at night and record LAST_SLEPT (key for iron farms). Bed blocked/occupied = no sleep. Villagers panic during raids.");
        M.put("trade", "Villagers restock twice daily (noon/dusk) and need access to their workstation. Zombie cures stack discounts. Use sanrVillagerTradeOnlyAi + villagerzone.");

        // ===== 红石 =====
        M.put("redstone", "Comparator measures container fill (1-15). Observer outputs a 1-tick pulse on block change. Piston pushes blocks. Redstone dust carries signal up to 15 blocks; repeaters extend it.");
        M.put("comparator", "Comparator has two modes: §aCompare§f (output if behind > side) and §aSubtract§f (output = behind - side). Measures container fill level 1-15.");
        M.put("observer", "Observer detects block state changes on its §aface (the arrow side)§f and emits a 1-tick pulse. Back side is the output.");
        M.put("piston", "Piston pushes/pulls blocks up to §a12 blocks§f. Honey blocks stick only to adjacent blocks; slime blocks transmit pull through chains.");
        M.put("redstone_advanced", "Item sorter: hopper + comparator (subtract) + redstone. Clock: observer + piston or repeater loop. Repeater: 4 delays (1-4 ticks). RS latch = memory switch.");

        // ===== 生物 =====
        M.put("ender", "Find a stronghold with 12 eyes of ender. §aDestroy the end crystals§f first (heals the dragon), then shoot from under the portal tower. Reward: elytra.");
        M.put("creeper", "Creepers hiss then explode—back off or hit-and-run. Struck by lightning → §acharged creeper§f (double blast). They fear cats. Drop gunpowder.");
        M.put("enderman", "Endermen fear §awater§f (rain hurts them) and attack when you §alook directly at their eyes§f. Wear a carved pumpkin to avoid aggro. Drop ender pearls.");
        M.put("zombie", "Zombies burn in daylight (unless helmet/shade/water). Desert variant §ahusk§f doesn't burn but gives hunger; water variant §adrowned§f drops tridents.");
        M.put("skeleton", "Skeletons shoot arrows and retreat up close. §awither skeleton§f in nether fortresses drops heads for the Wither. Use a shield.");
        M.put("guardian", "Guardians in ocean monuments shoot lasers and have spikes. §aElder Guardians§f (3) inflict §aMining Fatigue III§f—drink milk to clear it.");
        M.put("blaze", "Blazes spawn in nether fortress spawners, shoot fireballs. Drop §ablaze rods§f (brewing fuel / eye of ender). Snowballs interrupt their charge.");
        M.put("ghast", "Ghasts float in the Nether and shoot fireballs—§ahit them back with a sword§f to damage them. Drop ghast tears.");
        M.put("phantom", "Phantoms spawn at night if you haven't slept for §a3+ days§f. Drop phantom membranes for slow-falling potions / elytra repair. Sleep or cats repel them.");
        M.put("warden", "The Warden spawns in §aDeep Dark§f after repeated sculk shrieker triggers. It's §ablind§f and tracks sound—sneak, don't sprint, throw snowballs to distract.");
        M.put("wither", "§aWither§f: place 4 soul sand in a T and 3 wither skeleton heads on top. Use golden apples, strength potions, good gear.");
        M.put("witch", "Witches throw harmful potions. §aWitch farms§f use the fact that they drink potions at low health.");

        // ===== 资源 =====
        M.put("diamond", "Diamonds generate at §aY=-64 to 16§f, most dense around §aY=-59§f. Need an iron pickaxe or better. Cave explorations and strip-mining work well.");
        M.put("netherite", "§aAncient Debris§f at Nether §aY=8-22§f (most around Y=15). 4 debris + 4 gold ingots = netherite ingot. Upgrade diamond gear at a smithing table.");
        M.put("emerald", "Emeralds generate in mountains (Y=-16 to 32). Best source: trading with villagers (tools/armor for emeralds).");
        M.put("iron", "Iron ore at Y=-64 to 80. Efficient source: iron farm (villagers + beds) or killing iron golems.");
        M.put("gold", "Gold ore in the overworld and Nether. Piglin farms produce gold nuggets. Golden apple = 8 nuggets + apple.");
        M.put("gunpowder", "Gunpowder drops from creepers and in mineshaft chests. Creeper farms auto-farm it. Used for TNT, fireworks, splash potions.");
        M.put("bone_meal", "Bone meal = 3 per bone; bones drop from skeletons. Use it to §abonemeal crops§f and grow trees instantly.");

        // ===== 农场 =====
        M.put("crop", "Crops need §alight level 9+§f and farmland. Bone meal speeds growth. Wheat needs 8 stages; carrots/potatoes 4.");
        M.put("treefarm", "Tree farm: observer detects grown tree → piston pushes blocks → water collects logs. Advanced farms replant saplings with dispensers.");
        M.put("piglin", "Piglin bartering: throw gold ingots/nuggets, get random items (ender pearls, saddles, obsidian, enchanted books). Don't mine gold near them.");

        // ===== 附魔战斗 =====
        M.put("enchant_table", " Put §a15 bookshelves§f around the enchanting table (1 block gap, air between) for level-30 enchants. Lapislazuli is consumed.");
        M.put("mending", "§aMending§f uses collected XP orbs to repair your gear first. Get it from trading, fishing, or loot.");
        M.put("armor", "Armor: leather < gold < chain < iron < diamond < netherite. Best enchantments: Protection IV, Unbreaking III, Mending.");
        M.put("elytra", "Elytra in End city ships. §ajump in midair to glide§f, use fireworks for boost. Repair with phantom membranes.");
        M.put("combat", "§aCritical hits§f: attack while falling (jump + hit) for +50% damage. Use a shield to block; axes disable it for 2s.");
        M.put("enchant_list", "Weapons: Sharpness V, Sweeping III, Loot III. Bow: Power V, Infinity. Tools: Efficiency V, Fortune III, Mending. Armor: Protection IV.");

        // ===== 指令/内部 =====
        M.put("command", "Commands: §a/tp§f teleport, §a/give§f items, §a/time set day§f, §a/weather clear§f, §a/setblock§f, §a/effect§f, §a/summon§f. Selectors: @p @a @s @r @e.");
        M.put("gamerule", "§a/gamerule <rule> <true/false>§f. Common: keepInventory, doMobSpawning, doDaylightCycle, mobGriefing, doFireTick.");
        M.put("nbt", "NBT stores item/entity/block data. §a/data get/modify§f reads/writes it. /give with NBT gives custom items.");
        M.put("datapack", "Data packs go in §a/datapacks/§f and load with §a/reload§f. Custom recipes, loot tables, functions, tags, advancements.");
        M.put("command_block", "Command blocks: §aimpulse§f (once), §achain§f (pointed at), §arepeating§f (every tick). Combine with /execute for logic.");
        M.put("game_tick", "Minecraft runs §a20 ticks per second§f (50ms each). TPS 20 = smooth, MSPT < 50 = healthy.");
        M.put("world_seed", "A seed determines terrain, biomes, and structures. Same seed + same version = same world. Use §a/seed§f to view.");

        // ===== 常识 =====
        M.put("real_world", "Earth diameter ~12742km, circumference ~40000km. Capital of China: Beijing. Speed of light ~300000 km/s. Water is H₂O. Solar system has 8 planets.");
        M.put("real_math", "Primes are numbers >1 divisible only by 1 and themselves. Pythagorean theorem: a²+b²=c². Triangle angles sum to 180°. π≈3.14159.");
        M.put("real_science", "Newton's 3 laws, conservation of energy. Atoms = protons/neutrons/electrons. Photosynthesis: light + CO₂ + water → sugar + oxygen.");
        M.put("real_geo", "7 continents: Asia, Africa, North America, South America, Antarctica, Europe, Oceania. 4 oceans: Pacific, Atlantic, Indian, Arctic.");
        M.put("real_computer", "CPU = brain, RAM = temporary memory (lost on power off), disk = permanent storage. Binary uses 0/1; 8 bits = 1 byte.");

        // ===== 帮助/兜底 =====
        M.put("help", "Ask me §a@sanr <question>§f—200 topics: redstone, villagers, mobs, biomes, commands, crafting, real-world facts. Or §a@sanr think§f to see my reasoning.");
    }

    /** 取英文答案；没有则返回 null（调用方显示中文答案 + 提示）。 */
    public static String get(String intentId) {
        return M.get(intentId);
    }

    private EnAnswers() {
    }
}
