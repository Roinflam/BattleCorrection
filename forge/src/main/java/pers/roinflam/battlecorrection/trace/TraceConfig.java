package pers.roinflam.battlecorrection.trace;

import net.minecraftforge.common.ForgeConfigSpec;
import pers.roinflam.battlecorrection.config.ConfigBattle;

/**
 * battlecorrection-battle.toml 里的 damageTrace 段。段的位置由 {@link ConfigBattle} 留出，
 * Forge 平台实现在那里调 {@link #define}，键路径、注释、默认值和以前写在 ConfigBattle 里时一字不差。
 * 几项值在 ConfigBattle 建表时才填上，入口构造期注册配置之前别读。
 */
public final class TraceConfig {

    public static ForgeConfigSpec.BooleanValue OP_ONLY;
    public static ForgeConfigSpec.IntValue MAX_MINUTES;
    public static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> MOD_NAMES;
    public static ForgeConfigSpec.IntValue MERGE_TICKS;
    public static ForgeConfigSpec.IntValue MAX_DEPTH;
    public static ForgeConfigSpec.IntValue STATS_MAX_MINUTES;
    public static ForgeConfigSpec.IntValue STATS_PER_SECOND;
    public static ForgeConfigSpec.IntValue STATS_TOP_HITS;
    public static ForgeConfigSpec.IntValue STATS_MAX_ENTRIES;
    public static ForgeConfigSpec.ConfigValue<String> STATS_LANGUAGE;

    private TraceConfig() {
    }

    public static void define(ForgeConfigSpec.Builder builder) {
        // 伤害追踪
        builder.comment(
                "===============================================================",
                "Damage Trace - 伤害追踪（/battlecorrection damage）",
                "==============================================================="
        ).push("damageTrace");

        OP_ONLY = builder
                .comment(
                        "[EN] Only operators (level 2) may use damage tracing",
                        "     false = every player can trace their own damage and other players' damage (default)",
                        "[中文] 只允许 OP（2 级）使用伤害追踪",
                        "     false = 所有玩家都能追踪自己和其他玩家的伤害（默认）"
                )
                .define("damageTraceOpOnly", false);

        MAX_MINUTES = builder
                .comment(
                        "[EN] Tracing switches itself off after this many minutes (also the upper limit a player can request)",
                        "[中文] 追踪开启多少分钟后自动关闭（也是玩家能指定的最长时间）"
                )
                .defineInRange("damageTraceMaxMinutes", 10, 1, 120);

        MOD_NAMES = builder
                .comment(
                        "[EN] Mod names shown in the damage trace, one entry per mod in the form modid=Name",
                        "     Mods not listed use the bracketed name at the start of the jar file name, then the name declared by the mod",
                        "[中文] 伤害追踪里显示的模组名，每项写成 modid=名称",
                        "     未列出的模组依次使用 jar 文件名开头方括号内的名称、模组自身声明的名称"
                )
                .defineListAllowEmpty(java.util.List.of("damageTraceModNames"), java.util.List::of,
                        o -> o instanceof String str && str.indexOf('=') > 0);

        MERGE_TICKS = builder
                .comment(
                        "[EN] Hits started by the same attacker within this many ticks of the first one count as one attack",
                        "     (sweeps, area attacks and shotgun pellets landing on several targets). 0 = only the same tick",
                        "[中文] 同一发起者在第一击之后多少游戏刻内打出的伤害算作同一次攻击",
                        "     （横扫、范围攻击、霰弹同时命中多个目标）。0 = 只合并同一游戏刻"
                )
                .defineInRange("damageTraceMergeTicks", 1, 0, 20);

        MAX_DEPTH = builder
                .comment(
                        "[EN] How many levels of chained damage are recorded one by one (damage dealt while another damage is being resolved)",
                        "     Deeper levels are summarized as a single line in the level above",
                        "[中文] 连锁伤害（一次伤害结算过程中又引出的伤害）逐条记录的层数",
                        "     超出的层合并为上一层里的一行说明"
                )
                .defineInRange("damageTraceMaxDepth", 8, 1, 32);

        STATS_MAX_MINUTES = builder
                .comment(
                        "[EN] Longest run allowed for the server-wide damage statistics (/battlecorrection damage stats start)",
                        "[中文] 全服伤害统计（/battlecorrection damage stats start）单次最长可运行的分钟数"
                )
                .defineInRange("damageStatsMaxMinutes", 240, 1, 1440);

        STATS_PER_SECOND = builder
                .comment(
                        "[EN] While statistics run, how many hits per player per second are broken down step by step",
                        "     Further hits only add to counts and totals; canceled hits and lethal hits are still attributed. 0 = no limit",
                        "[中文] 全服统计期间每名玩家每秒最多逐步拆解的伤害次数",
                        "     超出的只计入次数和总量；被取消的伤害和致命伤害仍会记录来源。0 = 不限"
                )
                .defineInRange("damageStatsBreakdownsPerSecond", 10, 0, 10000);

        STATS_TOP_HITS = builder
                .comment(
                        "[EN] How many of the highest hits dealt by players are kept with their full breakdown in the report",
                        "[中文] 报告中保留完整拆解的玩家最高伤害条数"
                )
                .defineInRange("damageStatsTopHits", 30, 0, 200);

        STATS_MAX_ENTRIES = builder
                .comment(
                        "[EN] Upper limit of distinct entries (sources, player-source pairs, cancel and save sources) one run may hold",
                        "     New entries beyond the limit are merged into a single overflow entry, keeping memory bounded",
                        "[中文] 单次统计最多容纳的条目数（来源、玩家与来源的组合、取消与免死来源）",
                        "     超出后新出现的条目合并为一项「超出上限」，以限制内存占用"
                )
                .defineInRange("damageStatsMaxEntries", 20000, 1000, 500000);

        STATS_LANGUAGE = builder
                .comment(
                        "[EN] Language of the report files, e.g. zh_cn or en_us (falls back to English for names without a translation)",
                        "[中文] 报告文件使用的语言，例如 zh_cn、en_us（没有对应译名的名称使用英文）"
                )
                .define("damageStatsReportLanguage", "zh_cn");

        builder.pop();
    }
}
