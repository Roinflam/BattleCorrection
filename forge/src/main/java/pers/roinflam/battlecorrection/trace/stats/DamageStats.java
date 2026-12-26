package pers.roinflam.battlecorrection.trace.stats;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.TraceConfig;
import pers.roinflam.battlecorrection.trace.TraceRecord;
import pers.roinflam.battlecorrection.trace.TraceStep;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/**
 * 全服伤害统计：攻击方或受击方是玩家的每一下伤害都走一遍伤害追踪，流水收尾时按来源折成次数和数值，
 * 到时把汇总写成 battlecorrection/damage-stats/ 下的 json 和 txt。记录不下发客户端。
 * <p>
 * 统计和 /battlecorrection damage watch 共用追踪器，互不影响；没开统计时探针只多读一个静态布尔。
 * 每名玩家每秒逐步拆解的次数有上限，超出的伤害只跟数值（{@link TraceRecord#lite}），取消和免死照样归因。
 */
public final class DamageStats {

    private static final Logger LOGGER = LogUtils.getLogger();
    static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    static final String OVERFLOW = "\u0000overflow";

    public static volatile boolean running;
    /**
     * 默认排除机器使用的 FakePlayer。
     */
    public static volatile boolean includeFakePlayers;

    @Nullable
    private static volatile Session session;

    private DamageStats() {
    }

    @Nonnull
    public static Component message(@Nonnull String key, Object... args) {
        return StatsText.message(TraceConfig.STATS_LANGUAGE.get(), key, args);
    }

    public static synchronized boolean start(@Nonnull MinecraftServer server, int minutes, @Nullable UUID starter) {
        if (session != null) {
            return false;
        }
        String language = TraceConfig.STATS_LANGUAGE.get();
        StatsText.load(language);
        session = new Session(minutes, starter, TraceConfig.STATS_PER_SECOND.get(), TraceConfig.STATS_TOP_HITS.get(),
                TraceConfig.STATS_MAX_ENTRIES.get(), language);
        return true;
    }

    public static synchronized boolean cancelPreparation() {
        if (session == null || running) {
            return false;
        }
        session = null;
        return true;
    }

    // 关服时同步写完。还在准备时取消不生成报告。
    @Nullable
    public static synchronized Path stop(@Nonnull String reason, boolean sync) {
        Session s = session;
        if (s == null) {
            return null;
        }
        session = null;
        boolean started = running;
        running = false;
        DamageTracer.refreshActive();
        if (!started) {
            return null;
        }
        // 等各世界线程已开始的入账结束，之后报告线程只读这份统计。
        synchronized (s) {
            s.endMillis = System.currentTimeMillis();
        }
        Path dir = FMLPaths.GAMEDIR.get().resolve("battlecorrection").resolve("damage-stats");
        Path json = dir.resolve(s.name + ".json");
        Path txt = dir.resolve(s.name + ".txt");
        Runnable write = () -> {
            try {
                JsonObject report = StatsReport.json(s, reason);
                Files.createDirectories(dir);
                Files.writeString(json, StatsReport.GSON.toJson(report), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                Files.writeString(txt, StatsReport.txt(report), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                LOGGER.info("Damage statistics written to {}", json.toAbsolutePath());
            } catch (Throwable t) {
                LOGGER.error("Failed to write damage statistics {}", json.toAbsolutePath(), t);
            }
        };
        if (sync) {
            write.run();
        } else {
            Thread t = new Thread(write, "BattleCorrection damage stats writer");
            t.setDaemon(false);
            t.start();
        }
        return json;
    }

    // 加载语言文件的时间不计入统计时长。
    @Nullable
    public static synchronized Finished tick(@Nonnull MinecraftServer server) {
        Session s = session;
        if (s == null) {
            return null;
        }
        int now = server.getTickCount();
        if (!running) {
            if (StatsText.ready()) {
                s.begin(now);
                running = true;
                DamageTracer.refreshActive();
            }
            return null;
        }
        if (now % 20 == 0) {
            s.budget.clear();
        }
        if (now >= s.endTick) {
            Path p = stop("timer", false);
            return p != null ? new Finished(p, s.starter) : null;
        }
        return null;
    }

    public record Finished(@Nonnull Path report, @Nullable UUID starter) {
    }

    public record Status(boolean started, int elapsedSeconds, int remainingSeconds, long records, long lite, int entries,
                         int maxEntries, @Nonnull String name) {
    }

    @Nullable
    public static Status status(@Nonnull MinecraftServer server) {
        Session s = session;
        if (s == null) {
            return null;
        }
        if (!running) {
            return new Status(false, 0, s.minutes * 60, 0, 0, 0, s.maxEntries, s.name);
        }
        int now = server.getTickCount();
        synchronized (s) {
            return new Status(true, (now - s.startTick) / 20, Math.max(0, (s.endTick - now) / 20), s.records, s.liteRecords,
                    s.entries, s.maxEntries, s.name);
        }
    }

    public static boolean covers(@Nullable Entity e) {
        return running && e instanceof ServerPlayer && (includeFakePlayers || !(e instanceof FakePlayer));
    }

    /**
     * 这一下涉及的玩家这一秒的拆解额度是不是都用完了（没有玩家时为 false）
     */
    public static boolean overBudget(@Nullable Entity a, @Nullable Entity b) {
        Session s = session;
        if (!running || s == null || s.perSecond <= 0) {
            return false;
        }
        boolean any = false;
        if (covers(a)) {
            if (s.used(a.getUUID()) < s.perSecond) {
                return false;
            }
            any = true;
        }
        if (covers(b)) {
            if (s.used(b.getUUID()) < s.perSecond) {
                return false;
            }
            any = true;
        }
        return any;
    }

    public static void spend(@Nullable Entity a, @Nullable Entity b) {
        Session s = session;
        if (!running || s == null || s.perSecond <= 0) {
            return;
        }
        if (covers(a)) {
            s.spend(a.getUUID());
        }
        if (covers(b) && b != a) {
            s.spend(b.getUUID());
        }
    }

    public static void accept(@Nonnull TraceRecord r, @Nonnull LivingEntity victim, @Nonnull DamageSource src) {
        Session s = session;
        if (!running || s == null) {
            return;
        }
        Entity attacker = src.getEntity();
        boolean atkP = covers(attacker);
        boolean vicP = covers(victim);
        if (!atkP && !vicP) {
            return;
        }
        synchronized (s) {
            if (session == s && running) {
                s.accept(r, victim, attacker, atkP, vicP);
            }
        }
    }

    static final class Agg {
        long count;
        long pvpCount;
        double total;
        double pvpTotal;
        double ratioSum;
        long ratioN;
        double max;

        void add(double d, double ratio, boolean pvp) {
            double a = Math.abs(d);
            count++;
            total += a;
            if (pvp) {
                pvpCount++;
                pvpTotal += a;
            }
            if (!Double.isNaN(ratio)) {
                ratioSum += ratio;
                ratioN++;
            }
            max = Math.max(max, a);
        }
    }

    static final class Totals {
        long hits;
        long lite;
        long canceled;
        double entry;
        double fin;
        double dealt;
        double max;

        void add(TraceRecord r, boolean canceled) {
            hits++;
            if (r.lite) {
                lite++;
            }
            if (canceled) {
                this.canceled++;
                return;
            }
            entry += r.entry;
            fin += Math.max(0F, r.finalValue);
            dealt += Math.max(0F, r.healthLoss + r.absorbed);
            max = Math.max(max, r.finalValue);
        }
    }

    static final class Base {
        long count;
        double entry;
        double fin;
        double max;
    }

    static final class Cancel {
        long count;
        long lethal;
        String where = "";
    }

    static final class Save {
        final String kind;
        long count;
        double damage;
        double over;
        String where = "";
        final List<String> examples = new java.util.ArrayList<>();

        Save(String kind) {
            this.kind = kind;
        }
    }

    static final class PlayerAgg {
        final String name;
        final Totals dealt = new Totals();
        final Totals taken = new Totals();
        final Map<String, Agg> bonus = new HashMap<>();
        final Map<String, Agg> reduce = new HashMap<>();
        long saves;

        PlayerAgg(String name) {
            this.name = name;
        }
    }

    record Top(float value, JsonObject data) {
    }

    static final class Session {
        final int minutes;
        @Nullable
        final UUID starter;
        final int perSecond;
        final int topN;
        final int maxEntries;
        final String language;
        final String name;
        long startMillis;
        long endMillis;
        int startTick;
        int endTick;
        // 并行的各世界线程都会来扣额度，其余汇总字段在 synchronized (s) 里
        final Map<UUID, AtomicInteger> budget = new ConcurrentHashMap<>();

        long records;
        long liteRecords;
        long incomplete;
        final Totals pve = new Totals();
        final Totals pvp = new Totals();
        final Totals fromMob = new Totals();
        final Totals fromPlayer = new Totals();
        final Totals fromEnv = new Totals();
        final Map<String, Agg> bonus = new HashMap<>();
        final Map<String, Agg> reduce = new HashMap<>();
        final Map<String, Agg> incoming = new HashMap<>();
        final Map<String, Base> attacks = new HashMap<>();
        final Map<String, Cancel> cancelsTaken = new HashMap<>();
        final Map<String, Cancel> cancelsDealt = new HashMap<>();
        final Map<String, Save> saves = new HashMap<>();
        final Map<UUID, PlayerAgg> players = new HashMap<>();
        final PriorityQueue<Top> top = new PriorityQueue<>(Comparator.comparingDouble(Top::value));
        int entries;
        boolean overflow;

        Session(int minutes, @Nullable UUID starter, int perSecond, int topN, int maxEntries, String language) {
            this.minutes = minutes;
            this.starter = starter;
            this.perSecond = perSecond;
            this.topN = topN;
            this.maxEntries = maxEntries;
            this.language = language;
            this.name = LocalDateTime.now().format(FILE_TIME) + "-" + UUID.randomUUID().toString().substring(0, 8);
        }

        void begin(int now) {
            startMillis = System.currentTimeMillis();
            startTick = now;
            endTick = now + minutes * 1200;
        }

        int used(UUID id) {
            AtomicInteger n = budget.get(id);
            return n == null ? 0 : n.get();
        }

        void spend(UUID id) {
            budget.computeIfAbsent(id, k -> new AtomicInteger()).incrementAndGet();
        }

        <V> V entry(Map<String, V> map, String key, Function<String, V> make) {
            V v = map.get(key);
            if (v != null) {
                return v;
            }
            if (entries >= maxEntries) {
                overflow = true;
                key = OVERFLOW;
                v = map.get(key);
                if (v != null) {
                    return v;
                }
            }
            entries++;
            v = make.apply(key);
            map.put(key, v);
            return v;
        }

        PlayerAgg player(Entity e) {
            PlayerAgg p = players.get(e.getUUID());
            if (p == null) {
                entries++;
                p = new PlayerAgg(e instanceof Player pl ? pl.getGameProfile().getName() : e.getStringUUID());
                players.put(e.getUUID(), p);
            }
            return p;
        }

        void accept(TraceRecord r, LivingEntity victim, @Nullable Entity attacker, boolean atkP, boolean vicP) {
            records++;
            if (r.lite) {
                liteRecords++;
            }
            if (r.outcome == TraceRecord.Outcome.INCOMPLETE) {
                incomplete++;
            }
            boolean canceled = r.outcome == TraceRecord.Outcome.NO_DAMAGE && !isZero(r);
            if (atkP) {
                PlayerAgg p = player(attacker);
                (vicP ? pvp : pve).add(r, canceled);
                p.dealt.add(r, canceled);
                if (canceled && !vicP) {
                    cancel(cancelsDealt, r, false);
                }
                if (!canceled) {
                    Base b = entry(attacks, r.lite ? StatsReport.LITE_SOURCE : StatsText.key(r.source), k -> new Base());
                    b.count++;
                    b.entry += r.entry;
                    b.fin += Math.max(0F, r.finalValue);
                    b.max = Math.max(b.max, r.finalValue);
                    top(r, victim, attacker, vicP);
                }
            }
            if (vicP) {
                PlayerAgg p = player(victim);
                (attacker instanceof Player ? fromPlayer : attacker instanceof LivingEntity ? fromMob : fromEnv).add(r, canceled);
                p.taken.add(r, canceled);
                if (canceled) {
                    cancel(cancelsTaken, r, r.entry >= r.healthBefore && r.healthBefore > 0F);
                }
                save(r, victim, attacker, p);
            }
            if (r.lite || canceled) {
                return;
            }
            PlayerAgg ap = atkP ? player(attacker) : null;
            PlayerAgg vp = vicP ? player(victim) : null;
            boolean pvpHit = atkP && vicP;
            for (TraceStep st : r.steps) {
                if (!counted(st)) {
                    continue;
                }
                // 1.20.1 护甲超过 100 时原版公式会算出负伤害，负数按 0 记，不然减免比伤害本身还多
                double before = Math.max(0F, st.before());
                double after = Math.max(0F, st.after());
                double d = after - before;
                double ratio = before > 0 ? after / before : Double.NaN;
                String key = null;
                if (d > 0 && ap != null) {
                    key = sourceKey(st);
                    entry(bonus, key, k -> new Agg()).add(d, ratio, pvpHit);
                    entry(ap.bonus, key, k -> new Agg()).add(d, ratio, pvpHit);
                } else if (d > 0 && vp != null) {
                    key = sourceKey(st);
                    entry(incoming, key, k -> new Agg()).add(d, ratio, false);
                }
                if (d < 0 && vp != null) {
                    key = key != null ? key : sourceKey(st);
                    entry(reduce, key, k -> new Agg()).add(d, ratio, pvpHit);
                    entry(vp.reduce, key, k -> new Agg()).add(d, ratio, pvpHit);
                }
            }
        }

        private void cancel(Map<String, Cancel> map, TraceRecord r, boolean lethal) {
            String key = null;
            String where = "";
            for (TraceStep st : r.steps) {
                if (st.kind() == TraceStep.Kind.CANCEL) {
                    key = withMod(st, StatsText.key(st.who()));
                    String l = listener(st);
                    if (l != null) {
                        key = key + " · " + l;
                        where = fullWhere(st);
                    }
                }
            }
            if (key == null) {
                key = StatsText.key(r.outcomeText);
            }
            Cancel c = entry(map, key, k -> new Cancel());
            c.count++;
            if (lethal) {
                c.lethal++;
            }
            if (c.where.isEmpty()) {
                c.where = where;
            }
        }

        private void save(TraceRecord r, LivingEntity victim, @Nullable Entity attacker, PlayerAgg p) {
            String kind;
            String key;
            String where;
            float damage;
            TraceRecord.Save sv = r.save;
            if (sv != null) {
                kind = sv.kind();
                key = StatsText.text(sv.who());
                where = sv.where();
                damage = sv.damage();
            } else {
                if (r.lite || Float.isNaN(r.lethalLine) || r.victimHealthAfter <= 0F || r.lethalLine <= 0F) {
                    return;
                }
                TraceStep cross = null;
                for (TraceStep st : r.steps) {
                    if (counted(st) && st.before() >= r.lethalLine && st.after() < r.lethalLine) {
                        cross = st;
                    }
                }
                if (cross == null) {
                    return;
                }
                kind = "reduced";
                key = sourceKey(cross);
                where = fullWhere(cross);
                damage = cross.before();
            }
            Save s = entry(saves, kind + "\u0000" + key, k -> new Save(kind));
            s.count++;
            s.damage += damage;
            s.over += Math.max(0F, damage - r.lethalLine);
            if (s.where.isEmpty() && where != null) {
                s.where = where;
            }
            if (s.examples.size() < 5) {
                s.examples.add(StatsText.tr("battlecorrection.stats.report.save_example", p.name,
                        attacker != null ? StatsText.text(attacker.getName()) : StatsText.tr("battlecorrection.stats.report.environment"),
                        StatsReport.num(damage), StatsReport.num(r.lethalLine)));
            }
            p.saves++;
        }

        private void top(TraceRecord r, LivingEntity victim, Entity attacker, boolean pvpHit) {
            if (topN <= 0 || top.size() >= topN && r.finalValue <= top.peek().value()) {
                return;
            }
            JsonObject o = new JsonObject();
            o.addProperty("second", (System.currentTimeMillis() - startMillis) / 1000);
            o.addProperty("attacker", players.get(attacker.getUUID()).name);
            o.addProperty("attackerUuid", attacker.getStringUUID());
            o.addProperty("victim", StatsText.text(victim.getName()));
            o.addProperty("victimType", String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType())));
            o.addProperty("pvp", pvpHit);
            o.addProperty("damageType", r.damageType);
            o.addProperty("source", r.lite ? "" : StatsText.text(r.source));
            o.addProperty("entry", r.entry);
            o.addProperty("final", r.finalValue);
            o.addProperty("dealt", r.healthLoss + r.absorbed);
            o.addProperty("victimHealthBefore", r.healthBefore);
            o.addProperty("victimMaxHealth", victim.getMaxHealth());
            o.addProperty("outcome", StatsText.text(r.outcomeText));
            o.addProperty("lite", r.lite);
            o.addProperty("depth", r.depth);
            if (attacker instanceof LivingEntity living) {
                o.add("weapon", item(living.getMainHandItem()));
            }
            JsonArray steps = new JsonArray();
            for (TraceStep st : r.steps) {
                JsonObject so = new JsonObject();
                so.addProperty("kind", st.kind().name());
                so.addProperty("who", StatsText.text(st.who()));
                so.addProperty("mod", StatsText.text(st.mod()));
                so.addProperty("what", StatsText.text(st.what()));
                so.addProperty("phase", StatsText.text(st.phase()));
                so.addProperty("before", st.before());
                so.addProperty("after", st.after());
                String w = fullWhere(st);
                if (!w.isEmpty()) {
                    so.addProperty("where", w);
                }
                steps.add(so);
            }
            o.add("steps", steps);
            top.add(new Top(r.finalValue, o));
            if (top.size() > topN) {
                top.poll();
            }
        }
    }

    private static boolean isZero(TraceRecord r) {
        return r.outcomeText.getContents() instanceof TranslatableContents t && t.getKey().endsWith(".outcome.zero");
    }

    /**
     * 参与汇总的行：说明、取消不算；攻击方从 0 起算的那一行是基础值，不是加成
     */
    private static boolean counted(TraceStep st) {
        if (st.kind() == TraceStep.Kind.INFO || st.kind() == TraceStep.Kind.CANCEL) {
            return false;
        }
        if (st.before() == 0F && st.kind() == TraceStep.Kind.ATTACKER) {
            return false;
        }
        float d = st.after() - st.before();
        return Float.isFinite(d) && Math.abs(d) > 1.0E-4F;
    }

    /**
     * 来源名：模组 · 具体的物品 / 附魔 / 效果 / 属性；只知道模组时接监听方法，再不行接环节
     */
    @Nonnull
    static String sourceKey(@Nonnull TraceStep st) {
        String who = StatsText.key(st.who());
        switch (st.kind()) {
            case VANILLA:
                return StatsText.tr("battlecorrection.trace.who.vanilla") + " · " + who;
            case ATTACKER:
                return withMod(st, who);
            case UNKNOWN:
                return who + " · " + StatsText.key(st.what());
            default:
                String mod = StatsText.key(st.mod());
                if (!mod.isEmpty()) {
                    return mod + " · " + who;
                }
                String l = listener(st);
                if (l != null) {
                    return who + " · " + l;
                }
                String phase = StatsText.key(st.phase());
                return phase.isEmpty() ? who : who + " · " + phase;
        }
    }

    @Nonnull
    private static String withMod(@Nonnull TraceStep st, @Nonnull String who) {
        String mod = StatsText.key(st.mod());
        if (mod.isEmpty()) {
            return st.kind() == TraceStep.Kind.ATTACKER ? StatsText.tr("battlecorrection.trace.who.vanilla") + " · " + who : who;
        }
        return mod + " · " + who;
    }

    /**
     * 悬停第一行是「类名#方法」时取短类名，监听器写在哪个类里比模组名更能看出是哪个功能
     */
    @Nullable
    private static String listener(@Nonnull TraceStep st) {
        String w = fullWhere(st);
        if (w.isEmpty()) {
            return null;
        }
        int hash = w.indexOf('#');
        int dot = w.lastIndexOf('.', hash);
        return w.substring(dot + 1);
    }

    @Nonnull
    private static String fullWhere(@Nonnull TraceStep st) {
        List<Component> hover = st.hover();
        if (!hover.isEmpty() && hover.get(0).getContents() instanceof LiteralContents lit && lit.text().indexOf('#') > 0
                && hover.get(0).getSiblings().isEmpty()) {
            return lit.text();
        }
        return "";
    }

    @Nonnull
    private static JsonObject item(@Nonnull ItemStack stack) {
        JsonObject o = new JsonObject();
        o.addProperty("id", String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem())));
        if (stack.isEmpty()) {
            return o;
        }
        o.addProperty("name", StatsText.text(stack.getHoverName()));
        o.addProperty("count", stack.getCount());
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return o;
        }
        JsonArray keys = new JsonArray();
        for (String k : tag.getAllKeys()) {
            keys.add(k);
        }
        o.add("nbtKeys", keys);
        JsonObject ench = new JsonObject();
        for (Map.Entry<Enchantment, Integer> e : EnchantmentHelper.getEnchantments(stack).entrySet()) {
            ench.addProperty(String.valueOf(BuiltInRegistries.ENCHANTMENT.getKey(e.getKey())), e.getValue());
        }
        if (ench.size() > 0) {
            o.add("enchantments", ench);
        }
        if (tag.contains("AttributeModifiers")) {
            o.addProperty("attributeModifiers", cut(String.valueOf(tag.get("AttributeModifiers")), 800));
        }
        o.addProperty("nbt", cut(tag.toString(), 1500));
        return o;
    }

    @Nonnull
    private static String cut(@Nonnull String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…(" + s.length() + ")";
    }
}
