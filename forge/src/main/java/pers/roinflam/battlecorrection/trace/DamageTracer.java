package pers.roinflam.battlecorrection.trace;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.SweepingEdgeEnchantment;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.server.ServerLifecycleHooks;
import pers.roinflam.battlecorrection.mixin.trace.LivingEntityTraceAccessor;
import pers.roinflam.battlecorrection.network.ModNetwork;
import pers.roinflam.battlecorrection.trace.compat.ModTraces;
import pers.roinflam.battlecorrection.utils.Reference;
import pers.roinflam.battlecorrection.network.packet.DamageTraceS2CPacket;
import pers.roinflam.battlecorrection.trace.MixinSuspects.Spot;
import pers.roinflam.battlecorrection.trace.stats.DamageStats;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * 伤害追踪：mixin 探针调进来的入口都在这里。
 * <p>
 * 每个探针第一行先看 {@link #active}，没人开追踪时什么都不做。开着时只记和被追踪玩家有关的 hurt
 * （他打出的、他的弹射物打出的、他受到的）。
 * <p>
 * 记法：每次 hurt 一个栈帧，帧里带一个「当前值」。原版的每一步在探针那一刻按实体当时的状态复算，
 * 写成一行；事件里的 setAmount 由事件类上的 mixin 报上来，带调用者；到下一个能读到真实数值的检查点时，
 * 当前值和真实值对不上，差额就记成「未能归因」并附嫌疑名单。最后用实际掉血对账。
 */
public final class DamageTracer {

    /**
     * 有没有人开着追踪。所有探针先看它
     */
    public static volatile boolean active;

    public static final boolean HYBRID = classExists("org.bukkit.Bukkit");

    /**
     * 被追踪的玩家 → 看他流水的人 → 到期的游戏刻
     */
    private static final Map<UUID, Map<UUID, Long>> WATCHERS = new HashMap<>();

    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);
    private static int nextAttackId = 1;
    /**
     * 单次攻击最多逐条记录多少条，超出的连锁伤害只在上一层里记一行数量
     */
    static final int MAX_RECORDS_PER_ATTACK = 64;

    private record AttackKey(UUID id, boolean byAttacker) {
    }

    private static final class Attack {
        final int id;
        final long firstTick;
        @Nullable
        final UUID attacker;
        final UUID victim;
        final AtomicInteger records = new AtomicInteger();

        Attack(int id, long firstTick, @Nullable UUID attacker, UUID victim) {
            this.id = id;
            this.firstTick = firstTick;
            this.attacker = attacker;
            this.victim = victim;
        }
    }

    private static final Map<AttackKey, Attack> ATTACKS = new HashMap<>();
    private static final Map<UUID, Integer> OMITTED = new HashMap<>();

    /**
     * 每条流水收尾时回调一次（测试台和以后导出日志用）
     */
    @Nullable
    public static volatile Consumer<TraceRecord> sink;

    private static final ThreadLocal<Ctx> CTX = ThreadLocal.withInitial(Ctx::new);
    /**
     * 开关追踪时自增。ThreadLocal 只能清当前线程的，各世界分组线程上的 Ctx 取用时发现代数变了自己换新
     */
    private static volatile int generation;
    /**
     * 跑服务器刻的线程，每刻开头由 tickStart 收尾；不在它上面跑的世界（分组并行）由 levelTickStart 收尾
     */
    @Nullable
    private static volatile Thread serverThread;

    private enum Stage {
        ATTACK, SHIELD, HURT, DAMAGE
    }

    /**
     * 受伤管线上能读到真实数值的检查点，按执行顺序排。每个点带「从上一个点到这里跑过哪几段代码」，
     * 差额就只对着这几段找注入者。中间有点没走到（被别的模组提前返回）时，跳过的那几段一起算。
     */
    private enum Point {
        ENTRY(T.NORMAL, "hurt_entry", TracePhase.HURT, Spot.ATTACK, Spot.MOB_ATTACK, Spot.HURT),
        PLAYER_HURT(T.NORMAL, "hurt_entry", TracePhase.HURT, Spot.HURT),
        LIVING_HURT(T.NORMAL, "difficulty", TracePhase.HURT, Spot.HURT),
        ACTUALLY(T.NORMAL, "actually_hurt", TracePhase.HURT, Spot.HURT),
        HURT_EVENT(T.NORMAL, "hurt_event", TracePhase.ACTUALLY_HURT, Spot.ACTUALLY_HURT, Spot.HURT_EVENT),
        HURT_EVENT_END(T.EARLY, "hurt_event_residual", TracePhase.HURT_EVENT, Spot.HURT_EVENT),
        HURT_EVENT_LATE(T.LATE, "hurt_event_residual", TracePhase.HURT_EVENT, Spot.HURT_EVENT),
        ARMOR_IN(T.NORMAL, "armor_in", TracePhase.ACTUALLY_HURT, Spot.ACTUALLY_HURT),
        ARMOR_OUT(T.EARLY, "armor", TracePhase.ARMOR, Spot.ARMOR),
        ARMOR_LATE(T.LATE, "armor", TracePhase.ARMOR, Spot.ARMOR),
        MAGIC_IN(T.NORMAL, "magic_in", TracePhase.ACTUALLY_HURT, Spot.ACTUALLY_HURT),
        MAGIC_OUT(T.EARLY, "magic", TracePhase.MAGIC, Spot.MAGIC),
        MAGIC_LATE(T.LATE, "magic", TracePhase.MAGIC, Spot.MAGIC),
        DAMAGE_EVENT(T.NORMAL, "damage_event", TracePhase.ACTUALLY_HURT, Spot.ACTUALLY_HURT, Spot.DAMAGE_EVENT),
        DAMAGE_EVENT_END(T.EARLY, "damage_event_residual", TracePhase.DAMAGE_EVENT, Spot.DAMAGE_EVENT),
        DAMAGE_EVENT_LATE(T.LATE, "damage_event_residual", TracePhase.DAMAGE_EVENT, Spot.DAMAGE_EVENT);

        final T type;
        final String stage;
        final TracePhase phase;
        final Spot[] gap;

        Point(T type, String stage, TracePhase phase, Spot... gap) {
            this.type = type;
            this.stage = stage;
            this.phase = phase;
            this.gap = gap;
        }
    }

    /**
     * 检查点的种类。EARLY 是我们 priority 100 的 RETURN 探针（方法体刚算完，别人的 RETURN 注入还没跑），
     * LATE 是 priority 5000 的（别人的 RETURN 注入都跑完了）。看到差额的位置不同，可能改它的注入方式就不同
     */
    private enum T {
        NORMAL, EARLY, LATE
    }

    /**
     * 取消 / 撤销取消：当时占的执行序号、当时的值、监听优先级（读不到为 null）
     */
    private record CancelMark(Stage stage, boolean cancel, CallerInfo.Caller caller, int key, float cur,
                              @Nullable EventPriority priority) {
    }

    /**
     * 一行的阶段标题和标注（优先级 / 注入位置），见 {@link TraceStep#phase()}
     */
    private record Ph(@Nonnull Component phase, @Nonnull Component tag) {
    }

    /**
     * 结算期间每一次写血：写之前的血量、要写的值、谁调的（null 是原版 actuallyHurt 那一处，handler 为真是 mixin 包过的那一处）
     */
    private record HealthSet(float before, float value, @Nullable ModNames.Owner owner, boolean handler, int key, @Nonnull Ph ph) {
    }

    private static final class Frame {
        final LivingEntity victim;
        DamageSource source;
        /**
         * 最外层 hurt 是哪一层（0 LivingEntity、1 Player、2 ServerPlayer），子类 hurt 调 super 时一层层往里走
         */
        final int outer;
        int layer;
        final float health0;
        @Nullable
        TraceRecord rec;
        boolean livingSeen;
        float cur;
        float entryAmount;
        int invulTime;
        float lastHurt;
        boolean reachedActually;
        boolean finishedActually;
        float healthAtActually;
        float absorbAtActually;
        float absorbSnap = Float.NaN;
        boolean hardhatDone;
        boolean resistanceDone;
        boolean armorDone;
        boolean magicDone;
        boolean armorLateDone;
        boolean magicLateDone;
        boolean absorptionDone;
        boolean inBukkit;
        boolean attackCanceled;
        float blockedIgnored;
        Point lastPoint = Point.ENTRY;
        float childLoss;
        final List<CancelMark> cancels = new ArrayList<>();
        final List<TraceStep> shieldChanges = new ArrayList<>();
        final Set<String> plugins = new LinkedHashSet<>();
        final Set<String> pluginPriorities = new LinkedHashSet<>();
        final List<HealthSet> healthSets = new ArrayList<>();
        final List<Note> notes = new ArrayList<>();
        /**
         * 执行序号，每记一行或占一个位置就往前走；事后补的行按占好的序号插回去
         */
        int clock;
        /**
         * 正在派发的伤害事件（构造时记下，派发完清掉），用来读当时的监听优先级
         */
        @Nullable
        Event curEvent;
        @Nullable
        Frame parent;
        int parentKey;
        float parentCur;
        @Nullable
        Ph parentPh;
        int depth;
        @Nullable
        Attack attack;
        /**
         * 超出层数或条数上限、没有单独记录的连锁伤害次数，在第一次出现的位置记一行
         */
        int hidden;
        int hiddenKey;
        float hiddenCur;
        @Nullable
        Ph hiddenPh;
        /**
         * 还没进 actuallyHurt 时同一目标身上嵌套伤害掉的血（攻击判定事件里另打一次这类）
         */
        float preLoss;
        /**
         * 全服统计超出每秒拆解上限时只跟数值，不拼说明、不找调用者；取消那一行照记
         */
        boolean lite;
        /**
         * 没人在看、只给全服统计用：发起者只在界面上显示，不去找
         */
        boolean statsOnly;
        /**
         * 进入扣血、还没被谁解释过写血差额时的值，判断这一下是不是致命的
         */
        float writeValue = Float.NaN;
        boolean fatalWrite;
        @Nullable
        CallerInfo.Caller reviver;
        boolean totemCalled;
        boolean totemReturned;
        boolean totemHeld;
        boolean totemSaved;
        boolean dieCalled;
        @Nullable
        CallerInfo.Caller deathCanceler;
        /**
         * 这一刻查来源的时间用完后，没查来源、只记了数值的步数
         */
        int skipped;

        Frame(LivingEntity victim, DamageSource source, int layer) {
            this.victim = victim;
            this.source = source;
            this.outer = layer;
            this.layer = layer;
            this.health0 = victim.getHealth();
        }
    }

    private record Upstream(@Nullable Entity target, float amount, List<TraceStep> steps, @Nullable Component source,
                            @Nullable Component direct) {

        Upstream(@Nullable Entity target, float amount, List<TraceStep> steps) {
            this(target, amount, steps, null, null);
        }
    }

    /**
     * 别的模组自己算好伤害再调 hurt 时（拔刀剑、枪械、法术）报上来的明细
     *
     * @param source 这一击是什么打的，给玩家看的说法
     * @param direct 直接造成伤害的东西改叫什么（子弹没有语言条目时用枪名），不改为 null
     * @param amount 明细算到最后的值，和 hurt 收到的值对不上时照常按检查点归因
     */
    public record Breakdown(@Nonnull Component source, @Nullable Component direct, float amount, @Nonnull List<TraceStep> steps) {
    }

    /**
     * 本模组按配置 / 属性改伤害时先报上来的说法，紧接着的那次 setAmount 按它一条一行地记
     *
     * @param factor 乘了多少；NaN 时直接改成 value
     */
    private record Note(@Nonnull Component who, @Nullable Component what, float factor, float value, @Nonnull List<Component> hover) {
    }

    public record Crit(@Nonnull List<TraceStep> changes, @Nullable TraceStep step, float mod) {
    }

    private static final class Ctx {
        final ArrayDeque<Frame> stack = new ArrayDeque<>();
        @Nullable
        Upstream upstream;
        final List<TraceStep> critChanges = new ArrayList<>();
        @Nullable
        List<TraceStep> crit;
        @Nullable
        TraceStep critStep;
        float critMod = 1F;
        boolean critTracked;
        float lastMainHit;
        @Nullable
        Entity attackTarget;
        int gen;
        int tick = Integer.MIN_VALUE;
    }

    @Nonnull
    private static Ctx ctx() {
        Ctx c = CTX.get();
        int g = generation;
        if (c.gen != g) {
            c = new Ctx();
            c.gen = g;
            CTX.set(c);
        }
        return c;
    }

    private DamageTracer() {
    }

    // ---------------------------------------------------------------- 追踪开关

    public static synchronized void watch(@Nonnull UUID subject, @Nonnull UUID viewer, long untilTick) {
        if (!active) {
            generation++;
        }
        WATCHERS.computeIfAbsent(subject, k -> new HashMap<>()).put(viewer, untilTick);
        active = true;
        warmUp();
    }

    /**
     * 全服统计开始 / 结束时调
     */
    public static synchronized void refreshActive() {
        if (!active) {
            generation++;
        }
        setActive(!WATCHERS.isEmpty());
        if (active) {
            warmUp();
        }
    }

    public static synchronized void unwatch(@Nonnull UUID subject, @Nonnull UUID viewer) {
        Map<UUID, Long> viewers = WATCHERS.get(subject);
        if (viewers != null) {
            viewers.remove(viewer);
            if (viewers.isEmpty()) {
                WATCHERS.remove(subject);
            }
        }
        setActive(!WATCHERS.isEmpty());
    }

    private static boolean warmed;

    /**
     * 第一次开追踪时在后台把追踪用到的类加载好、把玩家类扫好。整合包里每加载一个类都要过一遍各模组的
     * 类转换，第一枪现加载几十个类要多卡几十毫秒
     */
    private static void warmUp() {
        MixinSuspects.prewarm(ServerPlayer.class);
        if (warmed) {
            return;
        }
        warmed = true;
        MixinSuspects.background(() -> {
            ClassLoader loader = DamageTracer.class.getClassLoader();
            for (String name : traceClassNames()) {
                try {
                    Class.forName(name, false, loader);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    @Nonnull
    private static List<String> traceClassNames() {
        List<String> out = new ArrayList<>();
        try {
            var file = net.minecraftforge.fml.ModList.get().getModFileById(Reference.MOD_ID);
            java.nio.file.Path root = file != null ? file.getFile().findResource("pers/roinflam/battlecorrection/trace") : null;
            if (root == null || !java.nio.file.Files.isDirectory(root)) {
                return out;
            }
            try (var paths = java.nio.file.Files.walk(root)) {
                paths.forEach(p -> {
                    String rel = root.relativize(p).toString().replace('\\', '/');
                    if (rel.endsWith(".class")) {
                        out.add("pers.roinflam.battlecorrection.trace." + rel.substring(0, rel.length() - 6).replace('/', '.'));
                    }
                });
            }
            out.add(DamageTraceS2CPacket.class.getName());
        } catch (Throwable ignored) {
        }
        return out;
    }

    /**
     * 关掉追踪时把这条线程上残留的帧和实体引用清掉，免得一直挂着旧实体
     */
    private static void setActive(boolean on) {
        on |= DamageStats.running;
        active = on;
        if (!on) {
            generation++;
            CTX.remove();
            OMITTED.clear();
        }
    }

    /**
     * viewer 正在看的所有人（含自己）
     */
    @Nonnull
    public static synchronized Map<UUID, Long> watchedBy(@Nonnull UUID viewer) {
        Map<UUID, Long> out = new HashMap<>();
        for (Map.Entry<UUID, Map<UUID, Long>> e : WATCHERS.entrySet()) {
            Long until = e.getValue().get(viewer);
            if (until != null) {
                out.put(e.getKey(), until);
            }
        }
        return out;
    }

    /**
     * 每秒调一次：过期的关掉，返回 (被追踪者, 查看者) 列表给调用方发提示
     */
    @Nonnull
    public static synchronized List<UUID[]> expire(long now, @Nonnull Set<UUID> online) {
        List<UUID[]> expired = new ArrayList<>();
        Iterator<Map.Entry<UUID, Map<UUID, Long>>> it = WATCHERS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Map<UUID, Long>> e = it.next();
            Iterator<Map.Entry<UUID, Long>> vit = e.getValue().entrySet().iterator();
            while (vit.hasNext()) {
                Map.Entry<UUID, Long> v = vit.next();
                boolean gone = !online.contains(v.getKey()) || !online.contains(e.getKey());
                if (gone || v.getValue() <= now) {
                    if (!gone) {
                        expired.add(new UUID[]{e.getKey(), v.getKey()});
                    }
                    vit.remove();
                }
            }
            if (e.getValue().isEmpty()) {
                it.remove();
            }
        }
        setActive(!WATCHERS.isEmpty());
        return expired;
    }

    public static synchronized void clearAll() {
        WATCHERS.clear();
        ATTACKS.clear();
        OMITTED.clear();
        setActive(false);
    }

    private static synchronized boolean isWatched(@Nullable Entity e) {
        return e != null && !WATCHERS.isEmpty() && WATCHERS.containsKey(e.getUUID());
    }

    private static boolean isSubject(@Nullable Entity e) {
        return isWatched(e) || DamageStats.covers(e);
    }

    /**
     * 要不要逐步拆：有人在看就拆；只是全服统计时看这几个玩家这一秒的额度用完没有
     */
    private static boolean detailed(@Nullable Entity a, @Nullable Entity b) {
        return isWatched(a) || isWatched(b) || !DamageStats.overBudget(a, b);
    }

    private static boolean isTracked(@Nonnull LivingEntity victim, @Nonnull DamageSource src) {
        return isSubject(victim) || isSubject(src.getEntity()) || isSubject(src.getDirectEntity());
    }

    // ---------------------------------------------------------------- hurt 入口 / 出口

    public static void hurtHead(@Nonnull LivingEntity victim, @Nonnull DamageSource src, float amount, int layer) {
        if (victim.level().isClientSide) {
            return;
        }
        Ctx ctx = ctx();
        Frame top = ctx.stack.peek();
        // ServerPlayer.hurt → super Player.hurt → super LivingEntity.hurt 是同一次伤害；
        // 来源可能在外层开头被换掉（Goetic、Enigmatic Addons），所以不比来源
        if (top != null && layer < top.layer && top.victim == victim && !top.reachedActually) {
            int from = top.layer;
            top.layer = layer;
            if (top.rec != null) {
                if (top.source != src) {
                    sourceSwapped(top, src, from);
                }
                if (layer == 0) {
                    top.livingSeen = true;
                    difficulty(top, amount);
                } else {
                    checkpoint(top, amount, Point.PLAYER_HURT);
                }
            }
            return;
        }
        Frame f = new Frame(victim, src, layer);
        ctx.stack.push(f);
        Upstream up = ctx.upstream;
        ctx.upstream = null;
        // 被追踪的人引出的连锁伤害可能跟他本人无关（目标打自己、反伤给第三者），挂在有记录的上层下面照样记
        Frame parent = recordedBelow(ctx, f);
        if (parent == null && !isTracked(victim, src)) {
            return;
        }
        if (up != null && up.target != victim && up.target != null) {
            up = null;
        }
        if (parent != null && parent.attack != null
                && (parent.depth >= maxDepth() || parent.attack.records.get() >= MAX_RECORDS_PER_ATTACK)) {
            hide(parent);
            return;
        }
        if (parent != null) {
            f.lite = parent.lite;
            f.statsOnly = parent.statsOnly;
        } else if (DamageStats.running && !isWatched(victim) && !isWatched(src.getEntity()) && !isWatched(src.getDirectEntity())) {
            f.statsOnly = true;
            f.lite = DamageStats.overBudget(victim, src.getEntity());
            if (!f.lite) {
                DamageStats.spend(victim, src.getEntity());
            }
        }
        if (!f.statsOnly && (!TraceBudget.available() || !TraceBudget.takeRecord())) {
            if (parent != null) {
                hide(parent);
            } else {
                omitted(victim, src);
            }
            return;
        }
        if (f.lite) {
            begin(ctx, f, parent, amount, null);
            return;
        }
        if (up == null) {
            Breakdown b = ModTraces.describe(src, victim, amount);
            if (b != null) {
                up = new Upstream(victim, b.amount(), b.steps(), b.source(), b.direct());
            }
        }
        begin(ctx, f, parent, amount, up);
    }

    @Nullable
    private static Frame recordedBelow(@Nonnull Ctx ctx, @Nonnull Frame f) {
        for (Frame below : ctx.stack) {
            if (below != f && below.rec != null) {
                return below;
            }
        }
        return null;
    }

    /**
     * 本刻记录额度用完、整次没记的伤害，按看的人攒着，每秒在聊天栏提示一次
     */
    private static void omitted(@Nonnull LivingEntity victim, @Nonnull DamageSource src) {
        synchronized (DamageTracer.class) {
            for (Entity e : new Entity[]{victim, src.getEntity(), src.getDirectEntity()}) {
                Map<UUID, Long> v = e != null ? WATCHERS.get(e.getUUID()) : null;
                if (v != null) {
                    for (UUID viewer : v.keySet()) {
                        OMITTED.merge(viewer, 1, Integer::sum);
                    }
                }
            }
        }
    }

    /**
     * 取走各查看者攒下的「没记的次数」
     */
    @Nonnull
    public static synchronized Map<UUID, Integer> takeOmitted() {
        if (OMITTED.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Integer> out = new HashMap<>(OMITTED);
        OMITTED.clear();
        return out;
    }

    private static void hide(@Nonnull Frame parent) {
        if (parent.hidden++ == 0) {
            parent.hiddenPh = here(parent);
            parent.hiddenKey = reserve(parent);
            parent.hiddenCur = parent.cur;
        }
    }

    private static int maxDepth() {
        try {
            return TraceConfig.MAX_DEPTH.get();
        } catch (IllegalStateException e) {
            return 8;
        }
    }

    private static int mergeTicks() {
        try {
            return TraceConfig.MERGE_TICKS.get();
        } catch (IllegalStateException e) {
            return 1;
        }
    }

    /**
     * 根记录归到哪次攻击：同一发起者（没有攻击者时按目标）在第一击之后 mergeTicks 刻内的根记录并成一次。
     * 按服务器刻算，各世界的 gameTime 不一定一致
     */
    @Nonnull
    private static synchronized Attack attackFor(@Nonnull LivingEntity victim, @Nullable Entity attacker) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        long now = server != null ? server.getTickCount() : victim.level().getGameTime();
        int window = mergeTicks();
        AttackKey key = attacker != null ? new AttackKey(attacker.getUUID(), true) : new AttackKey(victim.getUUID(), false);
        Attack a = ATTACKS.get(key);
        if (a != null && now >= a.firstTick && now - a.firstTick <= window && a.records.get() < MAX_RECORDS_PER_ATTACK) {
            return a;
        }
        if (ATTACKS.size() > 256) {
            ATTACKS.values().removeIf(old -> now - old.firstTick > window || now < old.firstTick);
        }
        a = new Attack(nextAttackId++, now, attacker != null ? attacker.getUUID() : null, victim.getUUID());
        ATTACKS.put(key, a);
        return a;
    }

    public static void hurtReturn(@Nonnull LivingEntity victim, boolean result, int layer) {
        if (victim.level().isClientSide) {
            return;
        }
        Ctx ctx = ctx();
        Frame top = ctx.stack.peek();
        if (top == null || (top.victim == victim && layer < top.outer)) {
            return;
        }
        // 正常情况下栈顶就是自己；中间有被别的模组提前返回、没走到 RETURN 的帧就一起弹掉
        while (!ctx.stack.isEmpty()) {
            Frame f = ctx.stack.pop();
            if (f.victim == victim) {
                finish(ctx, f, result, false);
                return;
            }
            finish(ctx, f, false, true);
        }
    }

    /**
     * 每 tick 开头：上一 tick 留下的帧说明有 hurt 没走到 RETURN（异常或被提前返回），收尾掉
     */
    public static void tickStart() {
        serverThread = Thread.currentThread();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        rollTick(ctx(), server != null ? server.getTickCount() : Integer.MIN_VALUE);
    }

    /**
     * 世界 tick 开头：这个世界不在服务器刻那条线程上跑时（分组并行），给这条线程做一次每刻开头的收尾
     */
    public static void levelTickStart(int now) {
        if (Thread.currentThread() == serverThread) {
            return;
        }
        Ctx ctx = ctx();
        if (ctx.tick != now) {
            rollTick(ctx, now);
        }
    }

    private static void rollTick(@Nonnull Ctx ctx, int now) {
        ctx.tick = now;
        ModTraces.tickStart();
        ctx.upstream = null;
        ctx.crit = null;
        ctx.attackTarget = null;
        while (!ctx.stack.isEmpty()) {
            finish(ctx, ctx.stack.pop(), false, true);
        }
    }

    private static void begin(@Nonnull Ctx ctx, @Nonnull Frame f, @Nullable Frame below, float amount, @Nullable Upstream up) {
        long t0 = System.nanoTime();
        try {
            begin0(f, below, amount, up);
        } finally {
            TraceBudget.charge(t0);
        }
    }

    private static void begin0(@Nonnull Frame f, @Nullable Frame below, float amount, @Nullable Upstream up) {
        LivingEntity victim = f.victim;
        DamageSource src = f.source;
        Entity attacker = src.getEntity();
        TraceRecord r = new TraceRecord();
        f.rec = r;
        r.id = NEXT_ID.getAndIncrement();
        if (below != null && below.rec != null && below.attack != null) {
            r.parentId = below.rec.id;
            f.parent = below;
            f.parentPh = here(below);
            f.parentKey = reserve(below);
            f.parentCur = below.cur;
            r.parentOrder = f.parentKey;
            f.depth = below.depth + 1;
            f.attack = below.attack;
        } else {
            f.attack = attackFor(victim, attacker);
        }
        f.attack.records.incrementAndGet();
        r.attackId = f.attack.id;
        r.depth = f.depth;
        r.rootAttackerId = f.attack.attacker;
        r.rootVictimId = f.attack.victim;
        r.gameTime = victim.level().getGameTime();
        Entity direct = src.getDirectEntity();
        r.attackerId = attacker != null ? attacker.getUUID() : null;
        r.victimId = victim.getUUID();
        r.healthBefore = victim.getHealth() + victim.getAbsorptionAmount();
        if (f.lite) {
            r.lite = true;
            r.damageType = damageTypeOf(src);
            f.invulTime = victim.invulnerableTime;
            f.lastHurt = lastHurt(victim);
            f.entryAmount = amount;
            r.entry = amount;
            f.cur = amount;
            return;
        }
        r.attacker = attacker != null ? attacker.getDisplayName().copy() : Component.translatable("battlecorrection.trace.no_attacker");
        r.direct = direct != null && direct != attacker ? TraceSources.entityName(direct) : Component.empty();
        r.victim = victim.getDisplayName().copy();
        r.damageType = src.typeHolder().unwrapKey().map(k -> k.location().toString()).orElse(src.getMsgId());
        if (attacker instanceof LivingEntity living && direct == attacker && !living.getMainHandItem().isEmpty()) {
            r.weapon = living.getMainHandItem().getHoverName().copy();
        }
        r.source = TraceSources.describe(src, attacker, direct, r.weapon);
        if (up != null && up.source != null) {
            r.source = up.source;
        }
        if (up != null && up.direct != null) {
            r.direct = up.direct;
        }
        r.victimMaxHealth = victim.getMaxHealth();

        CallerInfo.Caller caller = f.statsOnly ? CallerInfo.VANILLA : CallerInfo.find();
        r.initiator = caller.owner().name();
        r.initiatorHover.add(calledFrom(caller));

        f.invulTime = victim.invulnerableTime;
        f.lastHurt = lastHurt(victim);
        f.entryAmount = amount;
        r.entry = amount;

        if (up != null) {
            for (TraceStep st : up.steps) {
                add(f, st);
            }
            f.cur = up.amount;
            if (!TraceMath.close(up.amount, amount)) {
                CallerInfo.Caller override = CallerInfo.findHurtOverride(victim);
                if (override != null) {
                    step(f, ph(TracePhase.HURT), TraceStep.Kind.MOD, override.owner().name(),
                            Component.translatable("battlecorrection.trace.step.hurt_override"), amount,
                            List.of(Component.literal(override.where())));
                } else {
                    checkpoint(f, amount, Point.ENTRY);
                }
            }
        } else {
            step(f, ph(TracePhase.SOURCE), TraceStep.Kind.ATTACKER, r.source,
                    Component.translatable("battlecorrection.trace.step.entry", TraceMath.fmt(amount)), 0F, amount,
                    List.of(Component.translatable("battlecorrection.trace.hover.damage_type", r.damageType), calledFrom(caller)));
            if (caller != CallerInfo.SKIPPED) {
                modOf(f, caller.owner());
            }
        }
        f.cur = amount;
    }

    private static void finish(@Nonnull Ctx ctx, @Nonnull Frame f, boolean result, boolean broken) {
        if (f.rec == null) {
            finish0(ctx, f, result, broken);
            return;
        }
        long t0 = System.nanoTime();
        try {
            finish0(ctx, f, result, broken);
        } finally {
            TraceBudget.charge(t0);
        }
    }

    private static void finish0(@Nonnull Ctx ctx, @Nonnull Frame f, boolean result, boolean broken) {
        float healthNow = f.victim.getHealth();
        // 嵌套的 hurt 打在同一个目标身上，掉的血要从外层对账里扣掉。外层还没进 actuallyHurt 时
        // 记进 preLoss：那时外层还没取 healthAtActually，只影响「没走到扣血」那几条路
        for (Frame below : ctx.stack) {
            if (below.victim == f.victim && !below.finishedActually) {
                if (below.reachedActually) {
                    below.childLoss += f.health0 - healthNow;
                } else {
                    below.preLoss += f.health0 - healthNow;
                }
                break;
            }
        }
        TraceRecord r = f.rec;
        if (r == null) {
            return;
        }
        r.finalValue = f.cur;
        r.victimHealthAfter = healthNow;
        // hurt 在开头被别的模组取消时我们的 RETURN 不会跑（帧悬空），或者外层照常返回但原因说不清；
        // 只要血没掉，就按「谁在 hurt 里注入了可取消的开头」归因
        if (!f.reachedActually && TraceMath.close(f.health0 - healthNow - f.childLoss - f.preLoss, 0F)
                && (broken || reasonUnknown(f))) {
            List<MixinSuspects.Hit> hits = atLayer(f, f.layer,
                    new MixinSuspects.Query(Spot.HURT, Set.of(MixinSuspects.Kind.HEAD_CANCEL), NONE));
            if (!hits.isEmpty()) {
                blame(f, TracePhase.HURT, TraceStep.Kind.CANCEL, hits, "battlecorrection.trace.step.cancel.hurt_head", 0F);
                r.outcome = TraceRecord.Outcome.NO_DAMAGE;
                r.outcomeText = Component.translatable("battlecorrection.trace.outcome.canceled_by_mod");
                r.finalValue = 0F;
                r.healthLoss = 0F;
                r.mismatch = 0F;
                r.reconciled = true;
                done(f);
                return;
            }
        }
        if (broken) {
            r.outcome = TraceRecord.Outcome.INCOMPLETE;
            r.outcomeText = Component.translatable("battlecorrection.trace.outcome.incomplete");
            r.reconciled = false;
            r.healthLoss = f.health0 - healthNow - f.childLoss - f.preLoss;
        } else if (!f.reachedActually) {
            r.outcome = TraceRecord.Outcome.NO_DAMAGE;
            r.outcomeText = noDamageReason(f);
            r.healthLoss = f.health0 - healthNow - f.childLoss - f.preLoss;
            r.reconciled = TraceMath.close(r.healthLoss, 0F);
            r.mismatch = r.healthLoss;
            if (r.steps.isEmpty() || !TraceMath.close(f.cur, 0F)) {
                step(f, ph(TracePhase.HURT), TraceStep.Kind.INFO, Component.translatable("battlecorrection.trace.subj.result"),
                        r.outcomeText, 0F, List.of());
                r.finalValue = 0F;
            }
        } else {
            if (!f.finishedActually) {
                takeover(f);
            }
            if (DamageStats.running) {
                checkSave(f);
            }
            boolean hurt = r.healthLoss > 0F || r.absorbed > 0F;
            r.outcome = hurt ? TraceRecord.Outcome.APPLIED : TraceRecord.Outcome.NO_DAMAGE;
            r.outcomeText = r.dummy && hurt
                    ? Component.translatable("battlecorrection.trace.outcome.dummy", TraceMath.fmt(r.healthLoss))
                    : hurt
                    ? Component.translatable("battlecorrection.trace.outcome.applied", TraceMath.fmt(r.healthLoss), TraceMath.fmt(r.absorbed))
                    : Component.translatable("battlecorrection.trace.outcome.zero");
        }
        done(f);
    }

    /**
     * 收尾下发：按执行序号排好；嵌套的一击在父记录里占的那个位置补一行「这里另起一次伤害」
     */
    private static void done(@Nonnull Frame f) {
        TraceRecord r = f.rec;
        if (r == null) {
            return;
        }
        if (f.hidden > 0 && f.hiddenPh != null) {
            insert(f, f.hiddenKey, new TraceStep(TraceStep.Kind.INFO, Component.translatable("battlecorrection.trace.subj.chain"),
                    Component.translatable("battlecorrection.trace.step.nested_hidden", f.hidden),
                    f.hiddenCur, f.hiddenCur, List.of(Component.translatable("battlecorrection.trace.hover.nested_hidden",
                    maxDepth(), MAX_RECORDS_PER_ATTACK))).at(f.hiddenPh.phase, f.hiddenPh.tag));
        }
        if (f.skipped > 0) {
            Ph at = here(f);
            insert(f, reserve(f), new TraceStep(TraceStep.Kind.INFO, Component.translatableWithFallback("battlecorrection.trace.subj.tracer", "伤害追踪"),
                    Component.translatableWithFallback("battlecorrection.trace.step.lookup_skipped", "本刻伤害过多，有 %s 步未查来源，只记录了数值", f.skipped),
                    f.cur, f.cur, List.of(skippedHover())).at(at.phase, at.tag));
        }
        r.steps.sort(Comparator.comparingInt(TraceStep::order));
        Frame p = f.parent;
        if (p != null && p.rec != null && f.parentPh != null) {
            insert(p, f.parentKey, new TraceStep(TraceStep.Kind.INFO, r.initiator,
                    Component.translatable("battlecorrection.trace.step.nested", r.victim, TraceMath.fmt(r.healthLoss + r.absorbed)),
                    f.parentCur, f.parentCur, List.copyOf(r.initiatorHover)).at(f.parentPh.phase, f.parentPh.tag));
        }
        send(r, f.victim, f.source);
    }

    private static boolean reasonUnknown(@Nonnull Frame f) {
        return noDamageReason(f).getContents() instanceof TranslatableContents t && t.getKey().endsWith(".outcome.unknown");
    }

    /**
     * actuallyHurt 的 RETURN 没跑到、hurt 却正常返回了：actuallyHurt 被别的模组在中途接管（自己扣血后取消），
     * 实际掉血和流水对不上的那部分记在接管者头上
     */
    private static void takeover(@Nonnull Frame f) {
        absorption(f);
        float loss = f.healthAtActually - f.childLoss - f.victim.getHealth();
        if (f.lite) {
            f.cur = loss;
        } else if (!TraceMath.close(f.cur, loss)) {
            List<MixinSuspects.Hit> hits = suspects(f,
                    new MixinSuspects.Query(Spot.ACTUALLY_HURT, Set.of(MixinSuspects.Kind.HEAD_CANCEL), NONE));
            if (!hits.isEmpty()) {
                add(f, suspectStep(f.cur, loss, Component.translatable("battlecorrection.trace.stage.takeover"), hits,
                        List.of(), TracePhase.ACTUALLY_HURT));
                f.cur = loss;
            }
        }
        reconcile(f);
    }

    /**
     * 玩家的 hurt 分三层（ServerPlayer / Player / LivingEntity），知道事情出在哪层就只查那一层的类；别的生物查整条继承链
     */
    @Nonnull
    private static List<MixinSuspects.Hit> atLayer(@Nonnull Frame f, int layer, @Nonnull MixinSuspects.Query q) {
        if (f.outer == 0) {
            return suspects(f, q);
        }
        Entity attacker = f.source.getEntity();
        Class<?> at = layer == 2 ? ServerPlayer.class : layer == 1 ? Player.class : LivingEntity.class;
        return MixinSuspects.find(List.of(at), attacker != null ? attacker.getClass() : null, List.of(q));
    }

    private static void sourceSwapped(@Nonnull Frame f, @Nonnull DamageSource now, int layer) {
        List<MixinSuspects.Hit> hits = atLayer(f, layer, new MixinSuspects.Query(Spot.HURT, Set.of(MixinSuspects.Kind.SOURCE), NONE));
        blame(f, TracePhase.HURT, TraceStep.Kind.MOD, hits, "battlecorrection.trace.step.source_swapped", f.cur,
                Component.literal(damageTypeOf(f.source)), Component.literal(damageTypeOf(now)));
        f.source = now;
    }

    @Nonnull
    private static List<MixinSuspects.Hit> suspects(@Nonnull Frame f, @Nonnull MixinSuspects.Query q) {
        Entity attacker = f.source.getEntity();
        return MixinSuspects.find(f.victim.getClass(), attacker != null ? attacker.getClass() : null, List.of(q));
    }

    /**
     * 不是数值差额、而是「做了某件事」的一行（取消、换来源、强制格挡）：只有一个模组就写它，几个就并列，用 key_many 的说法
     */
    private static void blame(@Nonnull Frame f, @Nonnull TracePhase fallback, @Nonnull TraceStep.Kind kindIfKnown,
                              @Nonnull List<MixinSuspects.Hit> hits, @Nonnull String key, float after, Object... args) {
        Map<String, Set<Spot>> byMod = byMod(hits);
        Component who = byMod.isEmpty() ? unknownOr(hits) : whoOf(byMod);
        TraceStep.Kind kind = byMod.size() == 1 ? kindIfKnown : TraceStep.Kind.UNKNOWN;
        Component what = Component.translatable(byMod.size() > 1 ? key + "_many" : key, args);
        step(f, mixinPh(fallback, hits), kind, who, what, after, MixinSuspects.describe(hits));
    }

    @Nonnull
    private static Map<String, Set<Spot>> byMod(@Nonnull List<MixinSuspects.Hit> hits) {
        Map<String, Set<Spot>> byMod = new LinkedHashMap<>();
        for (MixinSuspects.Hit h : hits) {
            byMod.computeIfAbsent(h.mod(), k -> new LinkedHashSet<>()).add(h.spot());
        }
        return byMod;
    }

    @Nonnull
    private static Component whoOf(@Nonnull Map<String, Set<Spot>> byMod) {
        MutableComponent who = Component.empty();
        int n = 0;
        for (String mod : byMod.keySet()) {
            if (n == 3) {
                who.append(Component.translatable("battlecorrection.trace.who.more", byMod.size() - 3));
                break;
            }
            if (n++ > 0) {
                who.append(Component.translatable("battlecorrection.trace.list_sep"));
            }
            who.append(mod);
        }
        return who;
    }

    @Nonnull
    private static Component noDamageReason(@Nonnull Frame f) {
        LivingEntity v = f.victim;
        DamageSource s = f.source;
        if (f.attackCanceled) {
            return Component.translatable("battlecorrection.trace.outcome.attack_canceled");
        }
        if (v instanceof Player p && p.getAbilities().invulnerable && !s.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return Component.translatable("battlecorrection.trace.outcome.invulnerable_player");
        }
        if (v instanceof Player target && s.getEntity() instanceof Player attacker && attacker != target
                && !target.canHarmPlayer(attacker)) {
            return Component.translatable("battlecorrection.trace.outcome.pvp");
        }
        if (v.isInvulnerableTo(s)) {
            return Component.translatable("battlecorrection.trace.outcome.immune");
        }
        if (f.health0 <= 0F) {
            return Component.translatable("battlecorrection.trace.outcome.dead");
        }
        if (s.is(DamageTypeTags.IS_FIRE) && v.hasEffect(MobEffects.FIRE_RESISTANCE)) {
            return Component.translatable("battlecorrection.trace.outcome.fire_resistance");
        }
        if (v instanceof Player && s.scalesWithDifficulty() && v.level().getDifficulty() == Difficulty.PEACEFUL) {
            return Component.translatable("battlecorrection.trace.outcome.peaceful");
        }
        if (f.invulTime > 10 && !s.is(DamageTypeTags.BYPASSES_COOLDOWN)) {
            return Component.translatable("battlecorrection.trace.outcome.cooldown", TraceMath.fmt(f.lastHurt));
        }
        return Component.translatable("battlecorrection.trace.outcome.unknown");
    }

    // ---------------------------------------------------------------- 原版各步

    private static void difficulty(@Nonnull Frame f, float amount) {
        DamageSource s = f.source;
        float in = f.cur;
        float exp = in;
        Difficulty d = f.victim.level().getDifficulty();
        if (s.scalesWithDifficulty()) {
            if (d == Difficulty.EASY) {
                exp = Math.min(in / 2.0F + 1.0F, in);
            } else if (d == Difficulty.HARD) {
                exp = in * 3.0F / 2.0F;
            }
        }
        if (exp != in) {
            step(f, ph(TracePhase.HURT), TraceStep.Kind.VANILLA,
                    Component.translatable("battlecorrection.trace.subj.difficulty", d.getDisplayName()),
                    d == Difficulty.EASY ? Component.translatable("battlecorrection.trace.step.difficulty_easy")
                            : TraceMath.times(1.5F), exp,
                    List.of(Component.translatable(d == Difficulty.EASY
                            ? "battlecorrection.trace.hover.difficulty_easy" : "battlecorrection.trace.hover.difficulty_hard")));
        }
        checkpoint(f, amount, Point.LIVING_HURT);
    }

    public static void attackResult(@Nonnull LivingEntity victim, boolean ok) {
        Frame f = frame(victim);
        if (f != null) {
            f.curEvent = null;
        }
        if (f == null || ok) {
            return;
        }
        f.attackCanceled = true;
        CancelMark last = lastCancel(f, Stage.ATTACK);
        Component who = last != null ? last.caller.owner().name() : unknown();
        List<Component> hover = last != null ? List.of(Component.literal(last.caller.where())) : List.of();
        step(f, listener(TracePhase.ATTACK_EVENT, last != null ? last.priority : null), TraceStep.Kind.CANCEL, who,
                Component.translatable("battlecorrection.trace.step.cancel.attack"), 0F, hover);
    }

    public static void shieldResult(@Nonnull LivingEntity victim, @Nullable ShieldBlockEvent ev) {
        Frame f = frame(victim);
        if (f != null) {
            f.curEvent = null;
        }
        if (f == null || ev == null) {
            return;
        }
        if (f.lite) {
            f.shieldChanges.clear();
            if (HYBRID && !ev.isCanceled() && !(victim instanceof Player)) {
                f.blockedIgnored = ev.getBlockedDamage();
            }
            return;
        }
        if (HYBRID) {
            hardhat(f);
        }
        for (TraceStep st : f.shieldChanges) {
            add(f, st);
        }
        f.shieldChanges.clear();
        if (ev.isCanceled()) {
            CancelMark last = lastCancel(f, Stage.SHIELD);
            step(f, listener(TracePhase.SHIELD_EVENT, last != null ? last.priority : null), TraceStep.Kind.INFO,
                    last != null ? last.caller.owner().name() : unknown(),
                    Component.translatable("battlecorrection.trace.step.shield_canceled"), f.cur,
                    last != null ? List.of(Component.literal(last.caller.where())) : List.of());
            return;
        }
        // 原版只有举着盾 isDamageSourceBlocked 才会是 true，没举盾却走到了这里，是有模组改了格挡判定
        if (!victim.isBlocking()) {
            blame(f, TracePhase.HURT, TraceStep.Kind.MOD,
                    suspects(f, new MixinSuspects.Query(Spot.HURT, NONE, MixinSuspects.Kind.CHANGING)),
                    "battlecorrection.trace.step.shield_forced", f.cur);
        }
        float blocked = ev.getBlockedDamage();
        if (blocked == 0F) {
            return;
        }
        // 部分混合端的 CraftEventFactory 只给玩家加 BLOCKING 修正，别的生物这里照样减，到 Bukkit 事件重算时又加回去
        if (HYBRID && !(victim instanceof Player)) {
            f.blockedIgnored = blocked;
        }
        boolean changed = !TraceMath.close(blocked, ev.getOriginalBlockedDamage());
        step(f, ph(TracePhase.HURT), changed ? TraceStep.Kind.MOD : TraceStep.Kind.VANILLA,
                victim.getUseItem().isEmpty() ? Component.translatable("battlecorrection.trace.subj.shield")
                        : victim.getUseItem().getHoverName().copy(),
                Component.translatable("battlecorrection.trace.step.shield", TraceMath.fmt(blocked)), f.cur - blocked,
                List.of(Component.translatable("battlecorrection.trace.hover.shield", victim.getUseItem().getHoverName())));
    }

    public static void actuallyHurtHead(@Nonnull LivingEntity victim, @Nonnull DamageSource src, float amount) {
        Frame f = frame(victim);
        if (f == null || f.reachedActually) {
            return;
        }
        if (f.source != src) {
            sourceSwapped(f, src, f.layer);
        }
        f.reachedActually = true;
        f.healthAtActually = victim.getHealth();
        f.absorbAtActually = victim.getAbsorptionAmount();
        DamageSource s = f.source;
        if (s.is(DamageTypeTags.IS_FREEZING) && victim.getType().is(EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)) {
            step(f, ph(TracePhase.HURT), TraceStep.Kind.VANILLA, Component.translatable("battlecorrection.trace.subj.freeze"),
                    Component.translatable("battlecorrection.trace.step.freeze"),
                    f.cur * 5.0F,
                    List.of());
        }
        if (f.invulTime > 10 && !s.is(DamageTypeTags.BYPASSES_COOLDOWN)) {
            step(f, ph(TracePhase.HURT), TraceStep.Kind.VANILLA, Component.translatable("battlecorrection.trace.subj.cooldown"),
                    Component.translatable("battlecorrection.trace.step.cooldown", TraceMath.fmt(f.lastHurt)), f.cur - f.lastHurt,
                    List.of(Component.translatable("battlecorrection.trace.hover.cooldown")));
        }
        checkpoint(f, amount, Point.ACTUALLY);
    }

    public static void actuallyHurtReturn(@Nonnull LivingEntity victim) {
        Frame f = frame(victim);
        if (f == null || !f.reachedActually || f.finishedActually) {
            return;
        }
        reconcile(f);
    }

    /**
     * 对账：流水终值应该等于实际掉的血（夹在 0 和最大生命之间）
     */
    private static void reconcile(@Nonnull Frame f) {
        LivingEntity victim = f.victim;
        f.finishedActually = true;
        f.writeValue = f.cur;
        // 有的模组（L2 Damage Tracker）把扣血事件挪到金色心之前，吸收要到这里才看得到
        absorption(f);
        TraceRecord r = f.rec;
        float h0 = f.healthAtActually - f.childLoss;
        float h1 = victim.getHealth();
        r.healthLoss = h0 - h1;
        float expectedAfter = Math.max(0F, Math.min(victim.getMaxHealth(), h0 - Math.max(0F, f.cur)));
        if (f.cur < 0F) {
            expectedAfter = Math.min(victim.getMaxHealth(), h0 - f.cur);
        }
        float expectedLoss = h0 - expectedAfter;
        r.mismatch = r.healthLoss - expectedLoss;
        r.reconciled = TraceMath.close(r.healthLoss, expectedLoss);
        // 训练假人（MmmMmmMmmMmm）把扣血拦下，只在头上显示「原版要写的血 - 当前血」；按这个数对账
        if (!r.reconciled && isTrainingDummy(victim) && TraceMath.close(h1, h0)) {
            float shown = expectedLoss;
            for (HealthSet s : f.healthSets) {
                if (s.owner() == null && !s.handler()) {
                    shown = s.before() - s.value();
                    break;
                }
            }
            r.dummy = true;
            r.healthLoss = shown;
            r.mismatch = shown - expectedLoss;
            r.reconciled = TraceMath.close(r.mismatch, 0F);
            return;
        }
        if (!r.reconciled && h1 > 0F && !f.healthSets.isEmpty()) {
            explainHealthSets(f, r.mismatch);
            float after = Math.max(0F, Math.min(victim.getMaxHealth(), h0 - f.cur));
            r.mismatch = r.healthLoss - (h0 - after);
            r.reconciled = TraceMath.close(r.mismatch, 0F);
        }
    }

    private static boolean isTrainingDummy(@Nonnull LivingEntity victim) {
        return "dummmmmmy".equals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).getNamespace());
    }

    public static void setHealthHead(@Nonnull LivingEntity victim, float value) {
        if (victim.level().isClientSide) {
            return;
        }
        Frame f = frame(victim);
        if (f == null) {
            return;
        }
        if (DamageStats.running) {
            if (value <= 0F && victim.getHealth() > 0F) {
                f.fatalWrite = true;
            } else if (f.fatalWrite && value > 0F && f.reviver == null) {
                f.reviver = CallerInfo.setHealthFrame();
            }
        }
        if (f.lite || !f.reachedActually || f.finishedActually || f.healthSets.size() >= 8) {
            return;
        }
        absorption(f);
        CallerInfo.Direct d = CallerInfo.setHealthCaller();
        f.healthSets.add(new HealthSet(victim.getHealth(), value, d.owner(), d.handler(), reserve(f), here(f)));
    }

    /**
     * 流水终值和实际掉血对不上时，看结算期间的每一次写血：原版那一处写的数被改了、别的模组另外直接改了血、
     * 还是写进去以后又变了，分别记一行
     */
    private static void explainHealthSets(@Nonnull Frame f, float residual) {
        TraceRecord r = f.rec;
        if (r == null) {
            return;
        }
        boolean vanillaSeen = false;
        // 原版那一处写的应该正好是流水终值；别的模组先写的那几下已经算进 before，不影响这一处
        float dmg = Math.max(0F, f.cur);
        for (HealthSet s : f.healthSets) {
            float loss = s.before() - s.value();
            float extra;
            // 这一行插回写血那一刻；之前记下的数值不含这份差额，从它往后的行整体挪一下，累计值才接得上
            float at = valueAt(r, s.key(), f.cur);
            TraceStep st;
            if (s.owner() != null) {
                extra = loss;
                st = new TraceStep(TraceStep.Kind.MOD, s.owner().name(),
                        Component.translatable(extra >= 0F ? "battlecorrection.trace.step.set_health_more"
                                : "battlecorrection.trace.step.set_health_less", TraceMath.fmt(Math.abs(extra))), at, at + extra, List.of())
                        .at(s.ph().phase, s.ph().tag);
            } else if (!vanillaSeen && !s.handler()) {
                vanillaSeen = true;
                extra = loss - dmg;
                st = TraceMath.close(extra, 0F) ? null : suspectStep(at, at + extra,
                        Component.translatable("battlecorrection.trace.stage.set_health"),
                        suspects(f, new MixinSuspects.Query(Spot.ACTUALLY_HURT, Set.of(MixinSuspects.Kind.BODY), NONE)), List.of(),
                        TracePhase.ACTUALLY_HURT);
            } else {
                vanillaSeen = true;
                extra = s.handler() ? loss - dmg : loss;
                st = TraceMath.close(extra, 0F) ? null : suspectStep(at, at + extra,
                        Component.translatable("battlecorrection.trace.stage.set_health"),
                        suspects(f, new MixinSuspects.Query(Spot.ACTUALLY_HURT, Set.of(MixinSuspects.Kind.BODY), NONE)), List.of(),
                        TracePhase.ACTUALLY_HURT);
            }
            if (st != null && r.steps.size() < TraceRecord.MAX_STEPS) {
                for (int i = 0; i < r.steps.size(); i++) {
                    if (r.steps.get(i).order() > s.key()) {
                        r.steps.set(i, r.steps.get(i).shifted(extra));
                    }
                }
                insert(f, s.key(), st);
                f.cur += extra;
                residual -= extra;
            }
        }
        if (!TraceMath.close(residual, 0F)) {
            add(f, suspectStep(f.cur, f.cur + residual, Component.translatable("battlecorrection.trace.stage.health_write"),
                    suspects(f, MixinSuspects.Query.any(Spot.SET_HEALTH)), List.of(), TracePhase.ACTUALLY_HURT));
            f.cur += residual;
        }
    }

    public static void armorHead(@Nonnull LivingEntity victim, float amount) {
        Frame f = frame(victim);
        if (f == null || f.inBukkit || f.armorDone || !f.reachedActually) {
            return;
        }
        if (HYBRID) {
            hardhat(f);
        }
        checkpoint(f, amount, Point.ARMOR_IN);
    }

    public static void armorReturn(@Nonnull LivingEntity victim, float result) {
        Frame f = frame(victim);
        if (f == null || f.inBukkit || f.armorDone || !f.reachedActually) {
            return;
        }
        f.armorDone = true;
        DamageSource s = f.source;
        if (f.lite) {
            checkpoint(f, result, Point.ARMOR_OUT);
            return;
        }
        if (!s.is(DamageTypeTags.BYPASSES_ARMOR)) {
            // getArmorValue 本身可能被改过（star_fantasy_library 在 RETURN 换值），原版行按属性算，差的另起一行归因
            int armor = Mth.floor(victim.getAttributeValue(Attributes.ARMOR));
            int actualArmor = victim.getArmorValue();
            float toughness = (float) victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            float in = f.cur;
            float exp = CombatRules.getDamageAfterAbsorb(in, (float) armor, toughness);
            List<Component> hover = new ArrayList<>();
            hover.add(Component.translatable("battlecorrection.trace.hover.armor_formula"));
            hover.addAll(TraceMath.attributeLines(victim, Attributes.ARMOR, Component.translatable("attribute.name.generic.armor")));
            hover.addAll(TraceMath.attributeLines(victim, Attributes.ARMOR_TOUGHNESS,
                    Component.translatable("attribute.name.generic.armor_toughness")));
            if (exp != in || armor > 0) {
                Component subj = toughness > 0F
                        ? Component.translatable("battlecorrection.trace.subj.armor_toughness", armor, TraceMath.fmt(toughness))
                        : Component.translatable("battlecorrection.trace.subj.armor", armor);
                step(f, ph(TracePhase.ARMOR), TraceStep.Kind.VANILLA, subj, TraceMath.blocked(in, exp), exp, hover);
            }
            if (actualArmor != armor) {
                float modded = CombatRules.getDamageAfterAbsorb(in, (float) actualArmor, toughness);
                add(f, suspectStep(f.cur, modded, Component.translatable("battlecorrection.trace.stage.armor_value"),
                        suspects(f, MixinSuspects.Query.any(Spot.ARMOR_VALUE)),
                        List.of(Component.translatable("battlecorrection.trace.hover.armor_value", armor, actualArmor)), TracePhase.ARMOR));
                f.cur = modded;
            }
        }
        checkpoint(f, result, Point.ARMOR_OUT);
    }

    public static void magicHead(@Nonnull LivingEntity victim, float amount) {
        Frame f = frame(victim);
        if (f == null || f.inBukkit || f.magicDone || !f.reachedActually) {
            return;
        }
        if (HYBRID && !f.resistanceDone) {
            resistance(f);
        }
        checkpoint(f, amount, Point.MAGIC_IN);
    }

    public static void magicReturn(@Nonnull LivingEntity victim, float result) {
        Frame f = frame(victim);
        if (f == null || f.inBukkit || f.magicDone || !f.reachedActually) {
            return;
        }
        f.magicDone = true;
        DamageSource s = f.source;
        if (f.lite) {
            checkpoint(f, result, Point.MAGIC_OUT);
            f.absorbSnap = victim.getAbsorptionAmount();
            return;
        }
        if (!s.is(DamageTypeTags.BYPASSES_EFFECTS)) {
            if (!f.resistanceDone) {
                resistance(f);
            }
            if (f.cur > 0F && !s.is(DamageTypeTags.BYPASSES_ENCHANTMENTS)) {
                int k = EnchantmentHelper.getDamageProtection(victim.getArmorSlots(), s);
                if (k > 0) {
                    List<Component> hover = new ArrayList<>();
                    hover.add(Component.translatable("battlecorrection.trace.hover.protection_formula"));
                    hover.addAll(TraceMath.protectionLines(victim, s));
                    float after = CombatRules.getDamageAfterMagicAbsorb(f.cur, (float) k);
                    step(f, ph(TracePhase.MAGIC), TraceStep.Kind.VANILLA,
                            Component.translatable("battlecorrection.trace.subj.protection", k),
                            TraceMath.blocked(f.cur, after), after, hover);
                }
            } else if (f.cur <= 0F) {
                f.cur = 0F;
            }
        }
        checkpoint(f, result, Point.MAGIC_OUT);
        f.absorbSnap = victim.getAbsorptionAmount();
    }

    /**
     * 别的模组在护甲 / 魔法减伤 RETURN 处改的返回值到这里才看得到
     */
    public static void armorLate(@Nonnull LivingEntity victim, float result) {
        Frame f = frame(victim);
        if (f == null || f.inBukkit || !f.armorDone || f.armorLateDone) {
            return;
        }
        f.armorLateDone = true;
        checkpoint(f, result, Point.ARMOR_LATE);
    }

    public static void magicLate(@Nonnull LivingEntity victim, float result) {
        Frame f = frame(victim);
        if (f == null || f.inBukkit || !f.magicDone || f.magicLateDone) {
            return;
        }
        f.magicLateDone = true;
        checkpoint(f, result, Point.MAGIC_LATE);
    }

    private static void resistance(@Nonnull Frame f) {
        f.resistanceDone = true;
        LivingEntity v = f.victim;
        DamageSource s = f.source;
        MobEffectInstance eff = v.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if (s.is(DamageTypeTags.BYPASSES_EFFECTS) || eff == null || s.is(DamageTypeTags.BYPASSES_RESISTANCE)) {
            return;
        }
        int i = (eff.getAmplifier() + 1) * 5;
        int j = 25 - i;
        float x = f.cur * (float) j;
        float exp = Math.max(x / 25.0F, 0.0F);
        step(f, ph(TracePhase.MAGIC), TraceStep.Kind.VANILLA, TraceMath.effectName(eff), TraceMath.blocked(f.cur, exp), exp,
                List.of(Component.translatable("battlecorrection.trace.hover.resistance")));
    }

    private static void hardhat(@Nonnull Frame f) {
        if (f.hardhatDone) {
            return;
        }
        f.hardhatDone = true;
        if (f.source.is(DamageTypeTags.DAMAGES_HELMET) && !f.victim.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
            step(f, ph(TracePhase.HURT), TraceStep.Kind.VANILLA, f.victim.getItemBySlot(EquipmentSlot.HEAD).getHoverName().copy(),
                    Component.translatable("battlecorrection.trace.step.hardhat"),
                    f.cur * 0.75F, List.of());
        }
    }

    private static void absorption(@Nonnull Frame f) {
        if (f.absorptionDone) {
            return;
        }
        float before = Float.isNaN(f.absorbSnap) ? f.absorbAtActually : f.absorbSnap;
        float consumed = before - f.victim.getAbsorptionAmount();
        if (consumed > 0F) {
            f.absorptionDone = true;
            f.rec.absorbed = consumed;
            step(f, ph(TracePhase.ACTUALLY_HURT), TraceStep.Kind.VANILLA, Component.translatable("battlecorrection.trace.subj.absorption"),
                    Component.translatable("battlecorrection.trace.step.absorption", TraceMath.fmt(before), TraceMath.fmt(consumed)),
                    f.cur - consumed,
                    List.of(Component.translatable("battlecorrection.trace.hover.absorption")));
        }
    }

    // ---------------------------------------------------------------- 两个伤害事件

    public static void hurtEventHead(@Nonnull LivingEntity victim, float amount) {
        Frame f = frame(victim);
        if (f == null) {
            return;
        }
        checkpoint(f, amount, Point.HURT_EVENT);
    }

    public static void hurtEventReturn(@Nonnull LivingEntity victim, float result) {
        eventReturn(victim, result, Stage.HURT);
    }

    public static void damageEventHead(@Nonnull LivingEntity victim, float amount) {
        Frame f = frame(victim);
        if (f == null) {
            return;
        }
        absorption(f);
        checkpoint(f, amount, Point.DAMAGE_EVENT);
    }

    public static void damageEventReturn(@Nonnull LivingEntity victim, float result) {
        eventReturn(victim, result, Stage.DAMAGE);
    }

    public static void hurtEventLate(@Nonnull LivingEntity victim, float result) {
        Frame f = frame(victim);
        if (f != null && f.lastPoint.ordinal() < Point.HURT_EVENT_LATE.ordinal()) {
            checkpoint(f, result, Point.HURT_EVENT_LATE);
        }
    }

    public static void damageEventLate(@Nonnull LivingEntity victim, float result) {
        Frame f = frame(victim);
        if (f != null && f.lastPoint.ordinal() < Point.DAMAGE_EVENT_LATE.ordinal()) {
            checkpoint(f, result, Point.DAMAGE_EVENT_LATE);
        }
    }

    private static void eventReturn(@Nonnull LivingEntity victim, float result, @Nonnull Stage stage) {
        Frame f = frame(victim);
        if (f == null) {
            return;
        }
        CancelMark last = lastCancel(f, stage);
        if (last != null && last.cancel) {
            // 插回取消的那一刻；之后还收取消事件的监听器改的数，照它们当时的值列在后面
            Ph eph = listener(stage == Stage.HURT ? TracePhase.HURT_EVENT : TracePhase.DAMAGE_EVENT, last.priority);
            insert(f, last.key, new TraceStep(TraceStep.Kind.CANCEL, last.caller.owner().name(),
                    Component.translatable(stage == Stage.HURT ? "battlecorrection.trace.step.cancel.hurt"
                            : "battlecorrection.trace.step.cancel.damage"), last.cur, 0F,
                    List.of(Component.literal(last.caller.where())))
                    .at(eph.phase, eph.tag));
            f.cur = 0F;
        }
        checkpoint(f, result, stage == Stage.HURT ? Point.HURT_EVENT_END : Point.DAMAGE_EVENT_END);
        f.curEvent = null;
        f.notes.clear();
    }

    /**
     * LivingHurtEvent / LivingDamageEvent 的 setAmount
     */
    public static void onSetAmount(@Nonnull LivingEvent ev, float oldValue, float newValue) {
        Frame f = frame(ev.getEntity());
        if (f == null || oldValue == newValue) {
            return;
        }
        boolean hurt = ev instanceof LivingHurtEvent;
        checkpoint(f, oldValue, hurt ? Point.HURT_EVENT : Point.DAMAGE_EVENT);
        if (f.lite) {
            f.notes.clear();
            f.cur = newValue;
            return;
        }
        if (!f.notes.isEmpty()) {
            Ph ph = listener(hurt ? TracePhase.HURT_EVENT : TracePhase.DAMAGE_EVENT, ev.getPhase());
            Component self = ModNames.ofId(new ResourceLocation(Reference.MOD_ID, "x")).name();
            float v = oldValue;
            for (Note n : f.notes) {
                float after = Float.isNaN(n.factor()) ? n.value() : v * n.factor();
                add(f, new TraceStep(TraceStep.Kind.MOD, n.who(), n.what() != null ? n.what() : TraceMath.times(n.factor()),
                        v, after, n.hover()).at(ph.phase, ph.tag).withMod(self));
                v = after;
            }
            f.notes.clear();
            f.cur = v;
            if (TraceMath.close(v, newValue)) {
                f.cur = newValue;
                return;
            }
            oldValue = v;
        }
        CallerInfo.Caller c = CallerInfo.find();
        Component what = TraceMath.change(oldValue, newValue);
        step(f, listener(hurt ? TracePhase.HURT_EVENT : TracePhase.DAMAGE_EVENT, ev.getPhase()), TraceStep.Kind.MOD,
                c.object() != null ? c.object() : c.owner().name(), what, newValue,
                List.of(Component.literal(c.where()), Component.translatable(hurt
                        ? "battlecorrection.trace.hover.hurt_event" : "battlecorrection.trace.hover.damage_event")));
        if (c.object() != null) {
            modOf(f, c.owner());
        }
    }

    @Nonnull
    private static Component describeChange(@Nonnull String key, @Nonnull CallerInfo.Caller c, float oldValue, float newValue) {
        String op;
        if (oldValue != 0F && newValue != 0F && Math.signum(oldValue) == Math.signum(newValue)) {
            float ratio = newValue / oldValue;
            float pct = (ratio - 1F) * 100F;
            op = Math.abs(pct) < 1000F ? TraceMath.signed(pct) + "%" : "×" + TraceMath.fmt(ratio);
        } else {
            op = TraceMath.signed(newValue - oldValue);
        }
        Component obj = c.object();
        return obj != null
                ? Component.translatable(key + ".named", obj, op)
                : Component.translatable(key, op);
    }

    public static void onCancel(@Nonnull Event ev, boolean cancel) {
        Stage stage;
        LivingEntity entity;
        if (ev instanceof LivingAttackEvent e) {
            stage = Stage.ATTACK;
            entity = e.getEntity();
        } else if (ev instanceof ShieldBlockEvent e) {
            stage = Stage.SHIELD;
            entity = e.getEntity();
        } else if (ev instanceof LivingHurtEvent e) {
            stage = Stage.HURT;
            entity = e.getEntity();
        } else if (ev instanceof LivingDamageEvent e) {
            stage = Stage.DAMAGE;
            entity = e.getEntity();
        } else {
            return;
        }
        Frame f = frame(entity);
        if (f != null) {
            f.cancels.add(new CancelMark(stage, cancel, CallerInfo.find(), reserve(f), f.cur, ev.getPhase()));
        }
    }

    /**
     * 四个伤害事件构造时调：记下正在派发的是哪个，期间另起的伤害、直接写血就能标出当时的监听优先级
     */
    public static void eventCreated(@Nonnull LivingEvent ev) {
        Frame f = frame(ev.getEntity());
        if (f != null) {
            f.curEvent = ev;
        }
    }

    public static void onSetBlocked(@Nonnull ShieldBlockEvent ev, float oldValue, float newValue) {
        Frame f = frame(ev.getEntity());
        if (f == null || f.lite || oldValue == newValue) {
            return;
        }
        CallerInfo.Caller c = CallerInfo.find();
        Ph ph = listener(TracePhase.SHIELD_EVENT, ev.getPhase());
        f.shieldChanges.add(new TraceStep(TraceStep.Kind.INFO, c.owner().name(),
                Component.translatable("battlecorrection.trace.step.shield_change", TraceMath.fmt(oldValue), TraceMath.fmt(newValue)),
                f.cur, f.cur, List.of(Component.literal(c.where()))).at(ph.phase, ph.tag));
    }

    // ---------------------------------------------------------------- Bukkit（混合端）

    public static void bukkitHead() {
        Frame f = topTracked();
        if (f != null) {
            f.inBukkit = true;
            f.plugins.clear();
            f.pluginPriorities.clear();
        }
    }

    public static void bukkitReturn(@Nullable Object event) {
        Frame f = topTracked();
        if (f == null || event == null) {
            return;
        }
        LivingEntity living = f.victim;
        f.inBukkit = false;
        float fin;
        boolean canceled;
        try {
            fin = ((Number) event.getClass().getMethod("getFinalDamage").invoke(event)).floatValue();
            canceled = (Boolean) event.getClass().getMethod("isCancelled").invoke(event);
        } catch (Throwable t) {
            return;
        }
        Component who = f.plugins.isEmpty() ? Component.translatable("battlecorrection.trace.who.plugin")
                : Component.translatable("battlecorrection.trace.who.plugin_named", String.join(", ", f.plugins));
        Ph server = ph(TracePhase.SERVER_EVENT);
        Ph plugin = f.pluginPriorities.isEmpty() ? server : new Ph(server.phase,
                Component.translatable("battlecorrection.trace.tag.plugin", String.join("/", f.pluginPriorities)));
        if (canceled) {
            step(f, server, TraceStep.Kind.CANCEL, who, Component.translatable("battlecorrection.trace.step.cancel.plugin"), 0F,
                    List.of());
            return;
        }
        if (f.blockedIgnored > 0F) {
            step(f, server, TraceStep.Kind.INFO, Component.translatable("battlecorrection.trace.who.server"),
                    Component.translatable("battlecorrection.trace.step.shield_ignored", TraceMath.fmt(f.blockedIgnored)),
                    f.cur + f.blockedIgnored, List.of(Component.translatable("battlecorrection.trace.hover.shield_ignored")));
            f.blockedIgnored = 0F;
        }
        float absorb = living.getAbsorptionAmount();
        float expected = f.cur - (f.cur > 0F ? Math.min(f.cur, absorb) : 0F);
        if (!TraceMath.close(expected, fin)) {
            step(f, plugin, TraceStep.Kind.MOD, who, Component.translatable("battlecorrection.trace.step.plugin"), f.cur + (fin - expected),
                    List.of(Component.translatable("battlecorrection.trace.hover.plugin")));
        }
        f.absorbSnap = absorb;
    }

    public static void onBukkitSetDamage() {
        Frame target = null;
        for (Frame f : ctx().stack) {
            if (f.inBukkit) {
                target = f;
                break;
            }
        }
        if (target == null || target.lite) {
            return;
        }
        CallerInfo.Caller c = CallerInfo.find();
        if (c.owner().plugin()) {
            target.plugins.add(c.owner().display());
            String priority = CallerInfo.bukkitPriority();
            if (priority != null) {
                target.pluginPriorities.add(priority);
            }
        }
    }

    // ---------------------------------------------------------------- 攻击方

    public static void critHead(@Nonnull Player player, @Nullable Entity target) {
        Ctx ctx = ctx();
        ctx.critTracked = !player.level().isClientSide && (isSubject(player) || isSubject(target));
        ctx.critChanges.clear();
        ctx.crit = null;
        ctx.critStep = null;
    }

    public static void critReturn(@Nonnull Player player, @Nonnull Entity target, boolean vanillaCrit, float vanillaMod,
                                  @Nullable CriticalHitEvent result) {
        Ctx ctx = ctx();
        List<TraceStep> crit = new ArrayList<>(ctx.critChanges);
        ctx.critChanges.clear();
        ctx.critStep = null;
        if (result != null) {
            float mod = result.getDamageModifier();
            boolean vanillaOnly = vanillaCrit && crit.isEmpty();
            ctx.critMod = mod;
            ctx.critStep = new TraceStep(vanillaOnly ? TraceStep.Kind.ATTACKER : TraceStep.Kind.MOD,
                    vanillaOnly ? Component.translatable("battlecorrection.trace.subj.crit")
                            : (crit.isEmpty() ? unknown() : crit.get(crit.size() - 1).who()),
                    vanillaCrit ? TraceMath.times(mod) : Component.translatable("battlecorrection.trace.step.crit_forced", TraceMath.fmt(mod)),
                    0F, 0F, List.of(Component.translatable("battlecorrection.trace.hover.crit")))
                    .at(TracePhase.PLAYER_ATTACK.title(), Component.empty());
        }
        ctx.crit = crit;
    }

    public static void onCritModifier(@Nonnull CriticalHitEvent ev, float oldValue, float newValue) {
        if (oldValue == newValue || !ctx().critTracked) {
            return;
        }
        CallerInfo.Caller c = CallerInfo.find();
        Ph ph = listener(TracePhase.CRIT_EVENT, ev.getPhase());
        ctx().critChanges.add(new TraceStep(TraceStep.Kind.INFO, c.owner().name(),
                Component.translatable("battlecorrection.trace.step.crit_modifier", TraceMath.fmt(oldValue), TraceMath.fmt(newValue)),
                0F, 0F, List.of(Component.literal(c.where()))).at(ph.phase, ph.tag));
    }

    public static void onCritResult(@Nonnull CriticalHitEvent ev, @Nonnull Event.Result result) {
        if (!ctx().critTracked) {
            return;
        }
        CallerInfo.Caller c = CallerInfo.find();
        String key = switch (result) {
            case ALLOW -> "battlecorrection.trace.step.crit_allow";
            case DENY -> "battlecorrection.trace.step.crit_deny";
            default -> "battlecorrection.trace.step.crit_default";
        };
        Ph ph = listener(TracePhase.CRIT_EVENT, ev.getPhase());
        ctx().critChanges.add(new TraceStep(TraceStep.Kind.INFO, c.owner().name(), Component.translatable(key), 0F, 0F,
                List.of(Component.literal(c.where()))).at(ph.phase, ph.tag));
    }

    /**
     * Player.attack / Mob.doHurtTarget 开头记下目标，后面改参数的探针拿不到调用对象
     */
    public static void attackStart(@Nullable Entity target) {
        ctx().attackTarget = target;
    }

    /**
     * Player.attack 里主击调用 hurt 之前：把攻击力拆开
     */
    public static void playerAttack(@Nonnull Player player, float amount) {
        Ctx ctx = ctx();
        Entity target = ctx.attackTarget;
        ctx.attackTarget = null;
        ctx.lastMainHit = amount;
        List<TraceStep> crit = ctx.crit;
        TraceStep critStep = ctx.critStep;
        float critMod = ctx.critMod;
        ctx.crit = null;
        ctx.critStep = null;
        if (player.level().isClientSide || !(target instanceof LivingEntity living) || !(isSubject(player) || isSubject(living))
                || !detailed(player, living)) {
            return;
        }
        List<TraceStep> steps = new ArrayList<>(TraceMath.attributeSteps(player, Attributes.ATTACK_DAMAGE,
                Component.translatable("battlecorrection.trace.subj.base_attack")));
        float f = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float last = steps.isEmpty() ? 0F : steps.get(steps.size() - 1).after();
        if (!TraceMath.close(last, f)) {
            steps.add(new TraceStep(TraceStep.Kind.UNKNOWN, unknown(),
                    Component.translatable("battlecorrection.trace.step.attribute_mismatch"), last, f, List.of()));
        }
        float f2 = player.getAttackStrengthScale(0.5F);
        float charged = f * (0.2F + f2 * f2 * 0.8F);
        if (charged != f) {
            steps.add(new TraceStep(TraceStep.Kind.ATTACKER,
                    Component.translatable("battlecorrection.trace.subj.charge", TraceMath.fmt(f2 * 100F)),
                    Component.translatable("battlecorrection.trace.step.charge", TraceMath.fmt(0.2F + f2 * f2 * 0.8F)), f, charged,
                    List.of(Component.translatable("battlecorrection.trace.hover.charge"))));
        }
        float v = charged;
        if (crit != null) {
            for (TraceStep s : crit) {
                // 没暴击时倍率改了也不起作用（本模组自己就会按配置改倍率），不列出来
                if (critStep == null && s.what().getContents() instanceof TranslatableContents tc
                        && tc.getKey().equals("battlecorrection.trace.step.crit_modifier")) {
                    continue;
                }
                steps.add(new TraceStep(s.kind(), s.who(), s.what(), v, v, s.hover(), s.phase(), s.tag(), 0));
            }
        }
        if (critStep != null) {
            float after = v * critMod;
            steps.add(new TraceStep(critStep.kind(), critStep.who(), critStep.what(), v, after, critStep.hover()));
            v = after;
        }
        MobType type = living.getMobType();
        ItemStack weapon = player.getMainHandItem();
        float bonus = EnchantmentHelper.getDamageBonus(weapon, type) * f2;
        if (bonus != 0F) {
            List<Component> hover = new ArrayList<>(TraceMath.enchantBonusLines(weapon, type));
            hover.add(Component.translatable("battlecorrection.trace.hover.enchant_charge"));
            steps.add(TraceMath.enchantStep(weapon, type, v, v + bonus, hover));
            v += bonus;
        }
        if (!TraceMath.close(v, amount)) {
            steps.add(suspectStep(v, amount, Component.translatable("battlecorrection.trace.stage.attack"),
                    MixinSuspects.find(living.getClass(), player.getClass(), List.of(MixinSuspects.Query.any(Spot.ATTACK))), List.of(),
                    TracePhase.PLAYER_ATTACK));
        }
        ctx.upstream = new Upstream(target, amount, phased(steps, TracePhase.PLAYER_ATTACK));
    }

    public static void playerSweep(@Nonnull Player player, float amount) {
        if (player.level().isClientSide || !isSubject(player) || !detailed(player, null)) {
            return;
        }
        Ctx ctx = ctx();
        // 比例按横扫之刃等级自己算：getSweepingDamageRatio 的返回值可能被改过（Enigmatic Addons 雷鸣卷轴）
        int level = EnchantmentHelper.getEnchantmentLevel(Enchantments.SWEEPING_EDGE, player);
        float ratio = level > 0 ? SweepingEdgeEnchantment.getSweepingDamageRatio(level) : 0F;
        float exp = 1.0F + ratio * ctx.lastMainHit;
        List<TraceStep> steps = new ArrayList<>();
        steps.add(new TraceStep(TraceStep.Kind.ATTACKER, Component.translatable("battlecorrection.trace.subj.sweep"),
                Component.translatable("battlecorrection.trace.step.sweep", TraceMath.fmt(ctx.lastMainHit), TraceMath.fmt(ratio)),
                0F, exp, List.of()));
        float actualRatio = EnchantmentHelper.getSweepingDamageRatio(player);
        if (!TraceMath.close(actualRatio, ratio)) {
            float changed = 1.0F + actualRatio * ctx.lastMainHit;
            steps.add(suspectStep(exp, changed, Component.translatable("battlecorrection.trace.stage.sweep"),
                    MixinSuspects.find(player.getClass(), player.getClass(),
                            List.of(new MixinSuspects.Query(Spot.ATTACK, NONE, MixinSuspects.Kind.CHANGING))),
                    List.of(Component.translatable("battlecorrection.trace.hover.sweep_ratio", TraceMath.fmt(ratio),
                            TraceMath.fmt(actualRatio))), TracePhase.PLAYER_ATTACK));
            exp = changed;
        }
        if (!TraceMath.close(exp, amount)) {
            steps.add(suspectStep(exp, amount, Component.translatable("battlecorrection.trace.stage.sweep"),
                    MixinSuspects.find(player.getClass(), player.getClass(), List.of(MixinSuspects.Query.any(Spot.ATTACK))), List.of(),
                    TracePhase.PLAYER_ATTACK));
        }
        // 横扫拿不到被打的是谁，挂到紧接着的那次 hurt 上
        ctx.upstream = new Upstream(null, amount, phased(steps, TracePhase.PLAYER_ATTACK));
    }

    public static void mobAttack(@Nonnull Mob mob, float amount) {
        Entity target = ctx().attackTarget;
        ctx().attackTarget = null;
        if (mob.level().isClientSide || !(target instanceof LivingEntity living) || !isSubject(living) || !detailed(mob, living)) {
            return;
        }
        List<TraceStep> steps = new ArrayList<>(TraceMath.attributeSteps(mob, Attributes.ATTACK_DAMAGE,
                Component.translatable("battlecorrection.trace.subj.base_attack")));
        float v = (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float last = steps.isEmpty() ? 0F : steps.get(steps.size() - 1).after();
        if (!TraceMath.close(last, v)) {
            steps.add(new TraceStep(TraceStep.Kind.UNKNOWN, unknown(),
                    Component.translatable("battlecorrection.trace.step.attribute_mismatch"), last, v, List.of()));
        }
        ItemStack weapon = mob.getMainHandItem();
        float bonus = EnchantmentHelper.getDamageBonus(weapon, living.getMobType());
        if (bonus != 0F) {
            steps.add(TraceMath.enchantStep(weapon, living.getMobType(), v, v + bonus,
                    TraceMath.enchantBonusLines(weapon, living.getMobType())));
            v += bonus;
        }
        if (!TraceMath.close(v, amount)) {
            steps.add(suspectStep(v, amount, Component.translatable("battlecorrection.trace.stage.mob_attack"),
                    MixinSuspects.find(living.getClass(), mob.getClass(), List.of(MixinSuspects.Query.any(Spot.MOB_ATTACK))), List.of(),
                    TracePhase.MOB_ATTACK));
        }
        ctx().upstream = new Upstream(target, amount, phased(steps, TracePhase.MOB_ATTACK));
    }

    public static void totemHead(@Nonnull LivingEntity victim) {
        Frame f = frame(victim);
        if (f != null) {
            f.totemCalled = true;
            f.totemHeld = victim.getMainHandItem().is(Items.TOTEM_OF_UNDYING) || victim.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
        }
    }

    public static void totemReturn(@Nonnull LivingEntity victim, boolean saved) {
        Frame f = frame(victim);
        if (f != null) {
            f.totemReturned = true;
            f.totemSaved |= saved;
        }
    }

    public static void dieHead(@Nonnull LivingEntity victim) {
        Frame f = frame(victim);
        if (f != null) {
            f.dieCalled = true;
        }
    }

    public static void onDeathCanceled(@Nonnull LivingEntity victim, boolean cancel) {
        Frame f = frame(victim);
        if (f != null) {
            f.deathCanceler = cancel ? CallerInfo.find() : null;
        }
    }

    /**
     * 进扣血时这一下够打死目标、hurt 结束时它却还活着：按图腾、死亡事件被取消、血被写回去、die 被拦的顺序找是谁救的。
     * 伤害在扣血之前就被压到致命线以下的不在这里，统计那边按流水里跨过致命线的那一步算
     */
    private static void checkSave(@Nonnull Frame f) {
        TraceRecord r = f.rec;
        LivingEntity v = f.victim;
        if (r == null || !(v instanceof Player)) {
            return;
        }
        float line = f.healthAtActually - f.childLoss + f.absorbAtActually;
        r.lethalLine = line;
        if (line <= 0F || Float.isNaN(f.writeValue) || f.writeValue < line) {
            return;
        }
        boolean alive = v.getHealth() > 0F ? !v.isRemoved() : f.dieCalled && !isDead(v);
        if (!alive) {
            return;
        }
        float dmg = f.writeValue;
        if (f.deathCanceler != null) {
            r.save = new TraceRecord.Save("death_event", f.deathCanceler.owner().name(), f.deathCanceler.where(), dmg);
        } else if (f.totemSaved && f.totemHeld) {
            r.save = new TraceRecord.Save("totem", Component.translatable(Items.TOTEM_OF_UNDYING.getDescriptionId()), "", dmg);
        } else if (f.totemSaved || f.totemCalled && !f.totemReturned) {
            // 饰品栏图腾这类多在开头取消并返回 true，返回处的探针不会跑
            r.save = saveBy(f, "totem", dmg, new MixinSuspects.Query(Spot.DEATH, MixinSuspects.Kind.CHANGING, NONE));
        } else if (f.reviver != null && !f.reviver.owner().vanilla()) {
            r.save = new TraceRecord.Save("revive", f.reviver.owner().name(), f.reviver.where(), dmg);
        } else if (f.reviver != null && f.reviver.method().indexOf('$') >= 0) {
            r.save = saveBy(f, "revive", dmg, MixinSuspects.Query.any(Spot.DEATH), MixinSuspects.Query.any(Spot.ACTUALLY_HURT),
                    new MixinSuspects.Query(Spot.HURT, MixinSuspects.Kind.CHANGING, NONE));
        } else if (f.dieCalled) {
            r.save = saveBy(f, "die_blocked", dmg, new MixinSuspects.Query(Spot.DEATH, Set.of(MixinSuspects.Kind.HEAD_CANCEL), NONE));
        } else {
            r.save = saveBy(f, "health_kept", dmg, MixinSuspects.Query.any(Spot.SET_HEALTH),
                    new MixinSuspects.Query(Spot.ACTUALLY_HURT, Set.of(MixinSuspects.Kind.BODY, MixinSuspects.Kind.HEAD_CANCEL), NONE),
                    new MixinSuspects.Query(Spot.DEATH, MixinSuspects.Kind.CHANGING, NONE));
        }
    }

    @Nonnull
    private static TraceRecord.Save saveBy(@Nonnull Frame f, @Nonnull String kind, float dmg, @Nonnull MixinSuspects.Query... qs) {
        Entity attacker = f.source.getEntity();
        List<MixinSuspects.Hit> hits = MixinSuspects.find(f.victim.getClass(), attacker != null ? attacker.getClass() : null, List.of(qs));
        Map<String, Set<Spot>> byMod = byMod(hits);
        String where = f.reviver != null && f.reviver.method().indexOf('$') >= 0 ? f.reviver.where()
                : !hits.isEmpty() ? "mixin " + hits.get(0).mixin() : f.reviver != null ? f.reviver.where() : "";
        return new TraceRecord.Save(kind, byMod.isEmpty() ? unknownOr(hits) : whoOf(byMod), where, dmg);
    }

    private static boolean isDead(@Nonnull LivingEntity e) {
        try {
            return ((LivingEntityTraceAccessor) e).battlecorrection$isDead();
        } catch (Throwable t) {
            return e.isDeadOrDying();
        }
    }

    // ---------------------------------------------------------------- 给各模组适配用

    /**
     * 这一击和被追踪的人有关吗；适配代码先问这个，没人看就不去拆明细
     */
    public static boolean wants(@Nullable Entity attacker, @Nullable Entity target) {
        return active && (isSubject(attacker) || isSubject(target)) && detailed(attacker, target);
    }

    /**
     * 别的模组算完伤害、马上要对 target 调 hurt 时报明细。target 为 null 时挂到紧接着的那次 hurt 上
     */
    public static void offer(@Nullable Entity target, @Nonnull Breakdown b) {
        ctx().upstream = new Upstream(target, b.amount(), b.steps(), b.source(), b.direct());
    }

    /**
     * 拿走刚算完的暴击（CriticalHitEvent）结果，没有为 null。别的模组自己调 ForgeHooks.getCriticalHit 时用
     */
    @Nullable
    public static boolean isCritModifierStep(@Nonnull TraceStep s) {
        return s.what().getContents() instanceof TranslatableContents tc
                && tc.getKey().equals("battlecorrection.trace.step.crit_modifier");
    }

    public static Crit takeCrit() {
        Ctx ctx = ctx();
        List<TraceStep> changes = ctx.crit;
        TraceStep step = ctx.critStep;
        float mod = ctx.critMod;
        ctx.crit = null;
        ctx.critStep = null;
        if (changes == null && step == null) {
            return null;
        }
        return new Crit(changes == null ? List.of() : changes, step, mod);
    }

    /**
     * 本模组的监听器在 setAmount 之前报：这一下是哪条配置 / 哪个属性、乘了多少
     */
    public static void note(@Nonnull LivingEntity victim, @Nonnull Component who, float factor, @Nonnull List<Component> hover) {
        Frame f = frame(victim);
        if (f != null) {
            f.notes.add(new Note(who, null, factor, 0F, hover));
        }
    }

    /**
     * 同上，但不是乘法：直接改成 value（下限、上限这类）
     */
    public static void noteSet(@Nonnull LivingEntity victim, @Nonnull Component who, @Nonnull Component what, float value,
                               @Nonnull List<Component> hover) {
        Frame f = frame(victim);
        if (f != null) {
            f.notes.add(new Note(who, what, Float.NaN, value, hover));
        }
    }

    /**
     * 本模组配置文件里的某个倍率：主语写成「配置「近战攻击倍率」」，说明写成「伤害 ×2.5」
     */
    public static void noteConfig(@Nonnull LivingEntity victim, @Nonnull String key, float multiplier) {
        if (active && multiplier != 1F) {
            note(victim, Component.translatable("battlecorrection.trace.subj.config", Component.translatable("config.battlecorrection." + key)),
                    multiplier, List.of(Component.translatable("battlecorrection.trace.hover.config")));
        }
    }

    /**
     * 报了说明但最后没改数（几项倍率乘起来正好是 1）：丢掉，免得挂到下一个改数的模组头上
     */
    public static void dropNotes(@Nonnull LivingEntity victim) {
        Frame f = frame(victim);
        if (f != null) {
            f.notes.clear();
        }
    }

    public static boolean tracking(@Nullable LivingEntity victim) {
        return active && frame(victim) != null;
    }

    // ---------------------------------------------------------------- 公共小件

    @Nullable
    private static Frame frame(@Nullable LivingEntity victim) {
        if (victim == null) {
            return null;
        }
        for (Frame f : ctx().stack) {
            if (f.victim == victim) {
                return f.rec != null ? f : null;
            }
        }
        return null;
    }

    @Nullable
    private static Frame topTracked() {
        Frame f = ctx().stack.peek();
        return f != null && f.rec != null ? f : null;
    }

    @Nullable
    private static CancelMark lastCancel(@Nonnull Frame f, @Nonnull Stage stage) {
        CancelMark last = null;
        for (CancelMark m : f.cancels) {
            if (m.stage == stage) {
                last = m;
            }
        }
        return last;
    }

    private static void step(@Nonnull Frame f, @Nonnull Ph ph, @Nonnull TraceStep.Kind kind, @Nonnull Component who,
                             @Nonnull Component what, float after, @Nonnull List<Component> hover) {
        step(f, ph, kind, who, what, f.cur, after, hover);
    }

    private static void step(@Nonnull Frame f, @Nonnull Ph ph, @Nonnull TraceStep.Kind kind, @Nonnull Component who,
                             @Nonnull Component what, float before, float after, @Nonnull List<Component> hover) {
        if (f.rec == null) {
            return;
        }
        if (f.lite && kind != TraceStep.Kind.CANCEL) {
            f.cur = after;
            return;
        }
        add(f, new TraceStep(kind, who, what, before, after, hover).at(ph.phase, ph.tag));
        f.cur = after;
    }

    /**
     * 占一个执行序号。低 4 位留给同一位置上的多行
     */
    private static int reserve(@Nonnull Frame f) {
        return (f.clock++) << 4;
    }

    private static void add(@Nonnull Frame f, @Nonnull TraceStep s) {
        int key = reserve(f);
        insert(f, key, s);
    }

    private static void insert(@Nonnull Frame f, int key, @Nonnull TraceStep s) {
        TraceRecord r = f.rec;
        if (r != null && r.steps.size() < TraceRecord.MAX_STEPS && (!f.lite || s.kind() == TraceStep.Kind.CANCEL)) {
            r.steps.add(s.withOrder(key));
        }
    }

    /**
     * 执行序号 key 之前最后一行之后的值（还没排序，按 order 找）
     */
    private static float valueAt(@Nonnull TraceRecord r, int key, float fallback) {
        TraceStep best = null;
        for (TraceStep s : r.steps) {
            if (s.order() < key && (best == null || s.order() > best.order())) {
                best = s;
            }
        }
        return best != null ? best.after() : fallback;
    }

    @Nonnull
    public static List<TraceStep> phased(@Nonnull List<TraceStep> steps, @Nonnull TracePhase phase) {
        List<TraceStep> out = new ArrayList<>(steps.size());
        for (TraceStep s : steps) {
            out.add(s.phase().getString().isEmpty() ? s.at(phase.title(), s.tag()) : s);
        }
        return out;
    }

    @Nonnull
    private static Ph ph(@Nonnull TracePhase p) {
        return new Ph(p.title(), Component.empty());
    }

    /**
     * 事件监听器里做的：标出当时派发到哪个优先级。读不到（不是经事件总线派发的）就不写
     */
    @Nonnull
    private static Ph listener(@Nonnull TracePhase p, @Nullable EventPriority priority) {
        return new Ph(p.title(), priority == null ? Component.empty()
                : Component.translatable("battlecorrection.trace.tag.listener", priority.name()));
    }

    /**
     * 这一刻在哪：正在派发某个伤害事件就是那个事件（带当时的优先级），否则按走到了哪一段
     */
    @Nonnull
    private static Ph here(@Nonnull Frame f) {
        Event ev = f.curEvent;
        TracePhase p = ev != null ? TracePhase.of(ev) : null;
        if (p != null) {
            return listener(p, ev.getPhase());
        }
        if (f.inBukkit) {
            return ph(TracePhase.SERVER_EVENT);
        }
        return ph(f.reachedActually ? TracePhase.ACTUALLY_HURT : TracePhase.HURT);
    }

    /**
     * mixin 改的：只有一个模组时写它注入的那段方法、注入位置和 mixin priority；几个模组并列时分不出是哪段，用调用方给的阶段
     */
    @Nonnull
    private static Ph mixinPh(@Nonnull TracePhase fallback, @Nonnull List<MixinSuspects.Hit> hits) {
        if (byMod(hits).size() != 1) {
            return ph(fallback);
        }
        Map<String, Component> wheres = new LinkedHashMap<>();
        Set<Integer> priorities = new LinkedHashSet<>();
        for (MixinSuspects.Hit h : hits) {
            Component w = h.kind().where();
            wheres.putIfAbsent(w.getContents() instanceof TranslatableContents t ? t.getKey() : w.getString(), w);
            if (h.priority() >= 0) {
                priorities.add(h.priority());
            }
        }
        MutableComponent where = Component.empty();
        for (Component w : wheres.values()) {
            if (!where.getSiblings().isEmpty()) {
                where.append("/");
            }
            where.append(w);
        }
        StringBuilder pri = new StringBuilder();
        for (Integer p : priorities) {
            pri.append(pri.length() > 0 ? "/" : "").append(p);
        }
        Component tag = priorities.isEmpty() ? Component.translatable("battlecorrection.trace.tag.mixin_where", where)
                : Component.translatable("battlecorrection.trace.tag.mixin", where, pri.toString());
        return new Ph(TracePhase.of(hits.get(0).spot()).title(), tag);
    }

    /**
     * 能读到真实数值的地方：和推算值对不上就补一行，按这一段的注入者归因
     */
    private static void checkpoint(@Nonnull Frame f, float actual, @Nonnull Point point) {
        Point from = f.lastPoint;
        boolean forward = point.ordinal() > from.ordinal();
        if (forward) {
            f.lastPoint = point;
        }
        if (f.lite || TraceMath.close(f.cur, actual)) {
            f.cur = actual;
            return;
        }
        List<MixinSuspects.Query> queries = new ArrayList<>();
        if (forward) {
            Point[] all = Point.values();
            for (int i = from.ordinal() + 1; i < point.ordinal(); i++) {
                skippedQueries(all[i], i - 1 == from.ordinal(), queries);
            }
        }
        reachedQueries(point, queries);
        Entity attacker = f.source.getEntity();
        List<MixinSuspects.Hit> hits = MixinSuspects.find(f.victim.getClass(), attacker != null ? attacker.getClass() : null, queries);
        TracePhase fallback = f.curEvent != null && TracePhase.of(f.curEvent) != null ? TracePhase.of(f.curEvent) : point.phase;
        add(f, suspectStep(f.cur, actual, Component.translatable("battlecorrection.trace.stage." + point.stage), hits, List.of(),
                fallback));
        f.cur = actual;
    }

    private static final Set<MixinSuspects.Kind> NONE = Set.of();

    private static void reachedQueries(@Nonnull Point p, @Nonnull List<MixinSuspects.Query> out) {
        for (Spot spot : p.gap) {
            out.add(switch (p.type) {
                // 走到了这个点，说明这一段的主方法既没在开头被取消、也还没返回，能改数的只剩方法体里的注入
                case NORMAL, EARLY -> new MixinSuspects.Query(spot, Set.of(MixinSuspects.Kind.BODY), MixinSuspects.Kind.CHANGING);
                case LATE -> new MixinSuspects.Query(spot, Set.of(MixinSuspects.Kind.RETURN_MODIFY), NONE);
            });
        }
    }

    /**
     * 没走到的检查点：EARLY 没走到说明主方法在开头被取消了；LATE 没走到（而它前面的 EARLY 走到了）说明有人在 RETURN 处取消换了返回值
     */
    private static void skippedQueries(@Nonnull Point p, boolean previousReached, @Nonnull List<MixinSuspects.Query> out) {
        for (Spot spot : p.gap) {
            switch (p.type) {
                case NORMAL -> out.add(MixinSuspects.Query.any(spot));
                case EARLY -> out.add(new MixinSuspects.Query(spot, Set.of(MixinSuspects.Kind.HEAD_CANCEL), NONE));
                case LATE -> {
                    if (previousReached) {
                        out.add(new MixinSuspects.Query(spot, Set.of(MixinSuspects.Kind.RETURN_CANCEL), NONE));
                    }
                }
            }
        }
    }

    /**
     * 原版规则解释不了的差额：这一段只有一个模组注入过，就直接记在它头上；有几个就并列，写明分不出各改多少
     */
    @Nonnull
    private static TraceStep suspectStep(float before, float after, @Nonnull Component stage, @Nonnull List<MixinSuspects.Hit> hits,
                                         @Nonnull List<Component> extra, @Nonnull TracePhase fallback) {
        Ph ph = mixinPh(fallback, hits);
        return suspectStep0(before, after, stage, hits, extra).at(ph.phase, ph.tag);
    }

    @Nonnull
    private static TraceStep suspectStep0(float before, float after, @Nonnull Component stage, @Nonnull List<MixinSuspects.Hit> hits,
                                          @Nonnull List<Component> extra) {
        List<Component> hover = new ArrayList<>();
        hover.add(Component.translatable("battlecorrection.trace.hover.unknown", TraceMath.fmt(before), TraceMath.fmt(after)));
        hover.addAll(extra);
        Map<String, Set<Spot>> byMod = byMod(hits);
        if (byMod.size() == 1) {
            Map.Entry<String, Set<Spot>> only = byMod.entrySet().iterator().next();
            hover.add(Component.translatable("battlecorrection.trace.hover.suspect_one"));
            hover.addAll(MixinSuspects.describe(hits));
            return new TraceStep(TraceStep.Kind.MOD, Component.literal(only.getKey()),
                    Component.translatable("battlecorrection.trace.step.suspect_one", joinSpots(only.getValue()),
                            TraceMath.change(before, after)), before, after, hover);
        }
        hover.addAll(MixinSuspects.describe(hits));
        if (byMod.isEmpty()) {
            return new TraceStep(TraceStep.Kind.UNKNOWN, unknownOr(hits),
                    Component.translatable(after >= before ? "battlecorrection.trace.step.unknown_more" : "battlecorrection.trace.step.unknown_less",
                            TraceMath.fmt(Math.abs(after - before))), before, after, hover);
        }
        return new TraceStep(TraceStep.Kind.UNKNOWN, unknown(),
                Component.translatable(after >= before ? "battlecorrection.trace.step.suspect_many_more"
                                : "battlecorrection.trace.step.suspect_many_less",
                        TraceMath.fmt(Math.abs(after - before)), whoOf(byMod)), before, after, hover);
    }

    @Nonnull
    private static Component joinSpots(@Nonnull Set<Spot> spots) {
        MutableComponent out = Component.empty();
        boolean first = true;
        for (Spot sp : spots) {
            if (!first) {
                out.append(Component.translatable("battlecorrection.trace.list_sep"));
            }
            out.append(sp.label());
            first = false;
        }
        return out;
    }

    /**
     * 刚记下的那一行主语是具体的东西时，把所属模组挂成小标签
     */
    private static void modOf(@Nonnull Frame f, @Nonnull ModNames.Owner owner) {
        TraceRecord r = f.rec;
        if (r == null || r.steps.isEmpty() || owner.vanilla()) {
            return;
        }
        int last = r.steps.size() - 1;
        r.steps.set(last, r.steps.get(last).withMod(owner.name()));
    }

    @Nonnull
    private static Component vanilla() {
        return Component.translatable("battlecorrection.trace.who.vanilla");
    }

    @Nonnull
    private static Component unknown() {
        return Component.translatable("battlecorrection.trace.who.unknown");
    }

    /**
     * 没找到嫌疑：要么真没有，要么这类实体第一次碰到、后台还没分析完
     */
    @Nonnull
    private static Component unknownOr(@Nonnull List<MixinSuspects.Hit> hits) {
        return MixinSuspects.isPending(hits)
                ? Component.translatableWithFallback("battlecorrection.trace.who.analyzing", "来源分析中")
                : unknown();
    }

    @Nonnull
    private static Component calledFrom(@Nonnull CallerInfo.Caller c) {
        return c == CallerInfo.SKIPPED ? skippedHover() : Component.translatable("battlecorrection.trace.hover.called_from", c.where());
    }

    @Nonnull
    private static Component skippedHover() {
        return Component.translatableWithFallback("battlecorrection.trace.hover.lookup_skipped",
                "同一服务器刻内查找来源的耗时达到上限后，其余步骤只记录数值，以免拖慢服务器");
    }

    /**
     * 查来源的时间用完、跳过了一次走栈：记到这条线程上最里层有记录的那一次伤害上
     */
    static void lookupSkipped() {
        for (Frame f : ctx().stack) {
            if (f.rec != null) {
                f.skipped++;
                return;
            }
        }
    }

    private static float lastHurt(@Nonnull LivingEntity e) {
        try {
            return ((LivingEntityTraceAccessor) e).battlecorrection$getLastHurt();
        } catch (Throwable t) {
            return 0F;
        }
    }

    private static boolean classExists(@Nonnull String name) {
        try {
            Class.forName(name, false, DamageTracer.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------------------------------------------------------- 下发

    private static void send(@Nonnull TraceRecord r, @Nonnull LivingEntity victim, @Nonnull DamageSource src) {
        Consumer<TraceRecord> s = sink;
        if (s != null) {
            s.accept(r);
        }
        if (DamageStats.running) {
            DamageStats.accept(r, victim, src);
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        Set<UUID> viewers = new HashSet<>();
        synchronized (DamageTracer.class) {
            for (Entity e : new Entity[]{victim, src.getEntity(), src.getDirectEntity()}) {
                if (e != null) {
                    Map<UUID, Long> v = WATCHERS.get(e.getUUID());
                    if (v != null) {
                        viewers.addAll(v.keySet());
                    }
                }
            }
            // 连锁伤害的下层可能和被追踪的人无关（目标打自己、反伤给第三者），按整次攻击的发起者和目标也发一份
            for (UUID id : new UUID[]{r.rootAttackerId, r.rootVictimId}) {
                if (id != null) {
                    Map<UUID, Long> v = WATCHERS.get(id);
                    if (v != null) {
                        viewers.addAll(v.keySet());
                    }
                }
            }
        }
        if (viewers.isEmpty()) {
            return;
        }
        DamageTraceS2CPacket packet = new DamageTraceS2CPacket(r);
        for (UUID id : viewers) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                ModNetwork.sendToPlayer(p, packet);
            }
        }
    }

    @Nonnull
    public static String damageTypeOf(@Nonnull DamageSource src) {
        return src.typeHolder().unwrapKey().map(k -> k.location().toString()).orElse(src.getMsgId());
    }
}
