package pers.roinflam.battlecorrection.trace;

import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.common.ForgeHooks;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 「未能归因」时的嫌疑名单：从相关类上的 {@code @MixinMerged} 找出合并进来的 mixin，
 * 再回模组 jar 读这些 mixin 的注入注解，列出往这一段代码里注入过、且注入方式改得了数值的 mixin。
 * <p>
 * 追踪器在受伤管线上每隔一段放一个能读到真实数值的检查点，两个检查点之间跑的是哪几个方法是确定的（{@link Spot}）；
 * 再按差额是在哪种检查点上看到的（方法体算完、别人的 RETURN 之后、某个检查点被跳过）筛注入方式（{@link Kind}）。
 */
public final class MixinSuspects {

    private static final String MIXIN_MERGED = "org.spongepowered.asm.mixin.transformer.meta.MixinMerged";
    private static final String OWN_MIXINS = "pers.roinflam.battlecorrection.mixin.trace.";

    /**
     * 注入方式，决定它能在哪个时机改数值
     */
    public enum Kind {
        /**
         * 不可取消的 @Inject：改不了参数和返回值
         */
        PASSIVE,
        /**
         * 改方法体里的值：@Redirect、@ModifyArg、@ModifyVariable、@WrapOperation、@Overwrite……
         */
        BODY,
        /**
         * 可取消的 @Inject，注在开头或中间：直接提前返回
         */
        HEAD_CANCEL,
        /**
         * 可取消的 @Inject，注在 RETURN / TAIL：换掉返回值
         */
        RETURN_CANCEL,
        /**
         * MixinExtras 的 @ModifyReturnValue
         */
        RETURN_MODIFY,
        /**
         * @ModifyVariable / @ModifyArg 换的是对象（多半是伤害来源），不直接改数值，数值差额不往它头上算
         */
        SOURCE;

        public static final Set<Kind> CHANGING = EnumSet.of(BODY, HEAD_CANCEL, RETURN_CANCEL, RETURN_MODIFY);

        /**
         * 界面上的注入位置：开头 / 返回处 / 方法体内
         */
        @Nonnull
        public Component where() {
            return Component.translatable("battlecorrection.trace.inject." + switch (this) {
                case HEAD_CANCEL -> "head";
                case RETURN_CANCEL, RETURN_MODIFY -> "return";
                default -> "body";
            });
        }
    }

    private enum Side {
        VICTIM, ATTACKER, FIXED
    }

    /**
     * 一组方法：在哪个类上找（受击方 / 攻击方的整条继承链，或者固定的工具类），叫什么（Mojmap 和 SRG 都写）。
     * helper 是这一段主方法里调用的小方法，它们被改了在主方法算完时就能看到
     */
    private record Target(@Nonnull Side side, @Nullable Class<?> fixed, boolean helper, @Nonnull String[] names) {
    }

    private static Target victim(String... names) {
        return new Target(Side.VICTIM, null, false, names);
    }

    private static Target victimHelper(String... names) {
        return new Target(Side.VICTIM, null, true, names);
    }

    private static Target attacker(String... names) {
        return new Target(Side.ATTACKER, null, false, names);
    }

    private static Target fixed(Class<?> c, String... names) {
        return new Target(Side.FIXED, c, false, names);
    }

    private static Target fixedHelper(Class<?> c, String... names) {
        return new Target(Side.FIXED, c, true, names);
    }

    /**
     * 受伤管线上的一段代码，名字给玩家看，方法名只进悬停提示
     */
    public enum Spot {
        HURT(victim("hurt", "m_6469_"),
                victimHelper("isDamageSourceBlocked", "m_21275_"),
                fixedHelper(ForgeHooks.class, "onLivingAttack", "onPlayerAttack", "onShieldBlock")),
        ACTUALLY_HURT(victim("actuallyHurt", "m_6475_", "damageEntity0")),
        HURT_EVENT(fixed(ForgeHooks.class, "onLivingHurt")),
        // 护甲值单独一段：追踪器按护甲属性另算一行，改 getArmorValue 的不和护甲公式里的注入混在一起
        ARMOR_VALUE(victim("getArmorValue", "m_21230_")),
        ARMOR(victim("getDamageAfterArmorAbsorb", "m_21161_"),
                victimHelper("hurtArmor", "m_6472_"),
                fixedHelper(CombatRules.class, "getDamageAfterAbsorb", "m_19272_")),
        MAGIC(victim("getDamageAfterMagicAbsorb", "m_6515_"),
                fixedHelper(CombatRules.class, "getDamageAfterMagicAbsorb", "m_19269_"),
                fixedHelper(EnchantmentHelper.class, "getDamageProtection", "m_44856_")),
        DAMAGE_EVENT(fixed(ForgeHooks.class, "onLivingDamage")),
        SET_HEALTH(victim("setHealth", "m_21153_")),
        DEATH(victim("checkTotemDeathProtection", "m_21262_", "die", "m_6667_")),
        ATTACK(attacker("attack", "m_5706_"),
                fixedHelper(EnchantmentHelper.class, "getDamageBonus", "m_44833_", "getSweepingDamageRatio", "m_44821_"),
                fixedHelper(ForgeHooks.class, "getCriticalHit")),
        MOB_ATTACK(attacker("doHurtTarget", "m_7327_"),
                fixedHelper(EnchantmentHelper.class, "getDamageBonus", "m_44833_"));

        private final Target[] targets;

        Spot(Target... targets) {
            this.targets = targets;
        }

        @Nonnull
        public Component label() {
            return Component.translatable("battlecorrection.trace.spot." + name().toLowerCase(Locale.ROOT));
        }
    }

    /**
     * 查一段代码：主方法允许哪些注入方式，主方法里调用的小方法允许哪些
     */
    public record Query(@Nonnull Spot spot, @Nonnull Set<Kind> main, @Nonnull Set<Kind> helpers) {
        @Nonnull
        public static Query any(@Nonnull Spot spot) {
            return new Query(spot, Kind.CHANGING, Kind.CHANGING);
        }
    }

    /**
     * 一条嫌疑：哪个模组的哪个 mixin 用什么方式往哪一段里注入过
     */
    public record Hit(@Nonnull String mod, @Nonnull String mixin, @Nonnull Spot spot, @Nonnull String how, @Nonnull Kind kind,
                      int priority) {
    }

    private record Ref(@Nonnull String target, @Nonnull Kind kind, @Nonnull String how) {
    }

    private record Match(@Nonnull String mod, @Nonnull String mixin, int priority, @Nonnull Ref ref) {
    }

    /**
     * 一个类扫完的结果：每组方法上有哪些 mixin 注入，查的时候不用再逐个比对方法名
     */
    private record Scan(@Nonnull Map<Target, List<Match>> byTarget) {
        static final Scan EMPTY = new Scan(Map.of());

        @Nonnull
        List<Match> of(@Nonnull Target t) {
            return byTarget.getOrDefault(t, List.of());
        }
    }

    // 单独一个类：Spot 的常量构造时会回调本类，本类初始化时不能碰 Spot.values()
    private static final class AllTargets {
        static final List<Target> LIST;

        static {
            List<Target> all = new ArrayList<>();
            for (Spot s : Spot.values()) {
                all.addAll(Arrays.asList(s.targets));
            }
            LIST = List.copyOf(all);
        }
    }

    /**
     * 「还在后台扫」的标记。空表，调用方按「没找到嫌疑」处理，显示时用 {@link #isPending} 区分
     */
    private static final List<Hit> PENDING = Collections.unmodifiableList(new ArrayList<>());

    private static final Map<Class<?>, CompletableFuture<Scan>> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, List<Ref>> TARGETS = new ConcurrentHashMap<>();
    // 玩家类身上上千个 mixin，第一次扫要回 jar 读上千个类文件，不能放在世界 tick 里做
    private static final ExecutorService SCANNER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "BattleCorrection trace scan");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    private MixinSuspects() {
    }

    public static boolean isPending(@Nonnull List<Hit> hits) {
        return hits == PENDING;
    }

    /**
     * 放到扫描线程上做的杂活（预先加载追踪用到的类）
     */
    static void background(@Nonnull Runnable task) {
        SCANNER.execute(task);
    }

    /**
     * 追踪开启时先把玩家这条继承链和几个固定的工具类扫好
     */
    public static void prewarm(@Nonnull Class<?> entityClass) {
        for (Target t : AllTargets.LIST) {
            if (t.side == Side.FIXED) {
                scan(t.fixed);
            }
        }
        for (Class<?> c : chain(entityClass)) {
            scan(c);
        }
    }

    @Nonnull
    public static List<Hit> find(@Nonnull Class<?> victimClass, @Nullable Class<?> attackerClass, @Nonnull List<Query> queries) {
        return find(chain(victimClass), attackerClass, queries);
    }

    /**
     * 受击方只在给定的这几个类上找（知道停在哪一层时用）。有哪个类还没扫完就返回 {@link #PENDING}
     */
    @Nonnull
    public static List<Hit> find(@Nonnull List<Class<?>> victimClasses, @Nullable Class<?> attackerClass, @Nonnull List<Query> queries) {
        List<Hit> hits = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        boolean pending = false;
        for (Query q : queries) {
            for (Target t : q.spot.targets) {
                Set<Kind> allowed = t.helper ? q.helpers : q.main;
                if (allowed.isEmpty()) {
                    continue;
                }
                for (Class<?> c : classesOf(t, victimClasses, attackerClass)) {
                    Scan scan = scan(c);
                    if (scan == null) {
                        pending = true;
                        continue;
                    }
                    if (pending) {
                        continue;
                    }
                    for (Match m : scan.of(t)) {
                        if (allowed.contains(m.ref.kind) && seen.add(m.mixin + "|" + q.spot + "|" + m.ref.how)) {
                            hits.add(new Hit(m.mod, m.mixin, q.spot, m.ref.how, m.ref.kind, m.priority));
                        }
                    }
                }
            }
        }
        return pending ? PENDING : hits;
    }

    @Nonnull
    private static List<Class<?>> classesOf(@Nonnull Target t, @Nonnull List<Class<?>> victimClasses, @Nullable Class<?> attackerClass) {
        if (t.side == Side.FIXED) {
            return List.of(t.fixed);
        }
        return t.side == Side.VICTIM ? victimClasses : chain(attackerClass);
    }

    @Nonnull
    private static List<Class<?>> chain(@Nullable Class<?> start) {
        List<Class<?>> out = new ArrayList<>();
        for (Class<?> c = start; c != null && LivingEntity.class.isAssignableFrom(c); c = c.getSuperclass()) {
            out.add(c);
        }
        return out;
    }

    /**
     * 悬停提示用：每行「模组：mixin 短类名（哪一段，注入方式）」，最多 12 行
     */
    @Nonnull
    public static List<Component> describe(@Nonnull List<Hit> hits) {
        List<Component> out = new ArrayList<>();
        if (isPending(hits)) {
            out.add(Component.translatableWithFallback("battlecorrection.trace.suspects.pending",
                    "首次遇到这类实体，正在后台分析注入它的模组，稍后的伤害会列出结果"));
            return out;
        }
        if (hits.isEmpty()) {
            out.add(Component.translatable("battlecorrection.trace.suspects.none"));
            return out;
        }
        out.add(Component.translatable("battlecorrection.trace.suspects.title"));
        int n = 0;
        for (Hit h : hits) {
            if (n++ >= 12) {
                out.add(Component.translatable("battlecorrection.trace.suspects.more", hits.size() - 12));
                break;
            }
            String simple = h.mixin.substring(h.mixin.lastIndexOf('.') + 1);
            out.add(Component.translatable("battlecorrection.trace.suspects.line", h.mod, simple + " " + h.how, h.spot.label()));
        }
        return out;
    }

    /**
     * 注解里可能是 "hurt"、"hurt(Lnet/...;F)Z"、"Lnet/.../LivingEntity;hurt(...)Z" 这几种写法
     */
    private static boolean matches(@Nonnull String target, @Nonnull String[] names) {
        for (String n : names) {
            int i = target.indexOf(n);
            while (i >= 0) {
                boolean startOk = i == 0 || target.charAt(i - 1) == ';' || target.charAt(i - 1) == '.';
                int end = i + n.length();
                boolean endOk = end == target.length() || target.charAt(end) == '(';
                if (startOk && endOk) {
                    return true;
                }
                i = target.indexOf(n, i + 1);
            }
        }
        return false;
    }

    /**
     * 扫完返回结果；没扫过的交给后台线程，返回 null
     */
    @Nullable
    private static Scan scan(@Nonnull Class<?> c) {
        CompletableFuture<Scan> f = CACHE.get(c);
        if (f == null) {
            f = CACHE.computeIfAbsent(c, k -> TraceBudget.UNLIMITED
                    ? CompletableFuture.completedFuture(scanNow(k))
                    : CompletableFuture.supplyAsync(() -> scanNow(k), SCANNER));
        }
        return f.getNow(null);
    }

    @Nonnull
    private static Scan scanNow(@Nonnull Class<?> cls) {
        try {
            Map<String, Integer> mixins = new LinkedHashMap<>();
            Method[] methods;
            try {
                methods = cls.getDeclaredMethods();
            } catch (Throwable t) {
                return Scan.EMPTY;
            }
            for (Method method : methods) {
                Annotation[] annotations;
                try {
                    annotations = method.getDeclaredAnnotations();
                } catch (Throwable t) {
                    continue;
                }
                for (Annotation a : annotations) {
                    if (a.annotationType().getName().equals(MIXIN_MERGED)) {
                        mixins.putIfAbsent(String.valueOf(invoke(a, "mixin")),
                                invoke(a, "priority") instanceof Integer p ? p : -1);
                    }
                }
            }
            Map<Target, List<Match>> byTarget = new HashMap<>();
            for (Map.Entry<String, Integer> e : mixins.entrySet()) {
                String mixin = e.getKey();
                if (mixin.startsWith(OWN_MIXINS)) {
                    continue;
                }
                List<Ref> refs = TARGETS.computeIfAbsent(mixin, MixinSuspects::readTargets);
                if (refs.isEmpty()) {
                    continue;
                }
                String mod = ModNames.ofMixinClass(mixin).display();
                for (Ref r : refs) {
                    for (Target t : AllTargets.LIST) {
                        if (matches(r.target, t.names)) {
                            byTarget.computeIfAbsent(t, k -> new ArrayList<>()).add(new Match(mod, mixin, e.getValue(), r));
                        }
                    }
                }
            }
            return new Scan(byTarget);
        } catch (Throwable t) {
            return Scan.EMPTY;
        }
    }

    /**
     * 合并进目标类以后，注入注解已经被 mixin 去掉了，只剩 @MixinMerged；
     * 注入的是哪个方法、用什么方式只能回模组 jar 里读 mixin 类的原始字节码
     */
    @Nonnull
    private static List<Ref> readTargets(@Nonnull String mixinClass) {
        List<Ref> refs = new ArrayList<>();
        byte[] bytes = ModNames.classBytes(mixinClass);
        if (bytes == null) {
            return refs;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_FRAMES);
            for (MethodNode m : node.methods) {
                char ret = m.desc.charAt(m.desc.indexOf(')') + 1);
                boolean returnsObject = ret == 'L' || ret == '[';
                collect(m.visibleAnnotations, returnsObject, refs);
                collect(m.invisibleAnnotations, returnsObject, refs);
                if (hasAnnotation(m.visibleAnnotations, "Overwrite") || hasAnnotation(m.invisibleAnnotations, "Overwrite")) {
                    refs.add(new Ref(m.name + "(", Kind.BODY, "@Overwrite"));
                }
            }
        } catch (Throwable ignored) {
        }
        return refs;
    }

    private static boolean hasAnnotation(@Nullable List<AnnotationNode> annotations, @Nonnull String simpleName) {
        if (annotations != null) {
            for (AnnotationNode a : annotations) {
                if (a.desc.endsWith("/" + simpleName + ";")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void collect(@Nullable List<AnnotationNode> annotations, boolean returnsObject, @Nonnull List<Ref> out) {
        if (annotations == null) {
            return;
        }
        for (AnnotationNode a : annotations) {
            List<?> methods = value(a, "method") instanceof List<?> l ? l : null;
            if (methods == null) {
                continue;
            }
            String simple = a.desc.substring(a.desc.lastIndexOf('/') + 1, a.desc.length() - 1);
            Kind kind;
            String how = "@" + simple;
            if (simple.equals("Inject")) {
                boolean cancellable = Boolean.TRUE.equals(value(a, "cancellable"));
                boolean atReturn = atReturnOnly(value(a, "at"));
                kind = !cancellable ? Kind.PASSIVE : (atReturn ? Kind.RETURN_CANCEL : Kind.HEAD_CANCEL);
                how += atReturn ? " RETURN" : "";
                if (cancellable) {
                    how += " cancellable";
                }
            } else if (simple.equals("ModifyReturnValue")) {
                kind = Kind.RETURN_MODIFY;
            } else if (returnsObject && (simple.equals("ModifyVariable") || simple.equals("ModifyArg"))) {
                kind = Kind.SOURCE;
            } else {
                kind = Kind.BODY;
            }
            for (Object o : methods) {
                out.add(new Ref(String.valueOf(o), kind, how));
            }
        }
    }

    @Nullable
    private static Object value(@Nonnull AnnotationNode a, @Nonnull String key) {
        if (a.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (key.equals(a.values.get(i))) {
                return a.values.get(i + 1);
            }
        }
        return null;
    }

    /**
     * {@code at} 是单个 @At 或一组 @At，全是 RETURN / TAIL 才算「只在返回处」
     */
    private static boolean atReturnOnly(@Nullable Object at) {
        List<?> list = at instanceof List<?> l ? l : (at != null ? List.of(at) : List.of());
        if (list.isEmpty()) {
            return false;
        }
        for (Object o : list) {
            if (!(o instanceof AnnotationNode n)) {
                return false;
            }
            Object v = value(n, "value");
            if (!"RETURN".equals(v) && !"TAIL".equals(v)) {
                return false;
            }
        }
        return true;
    }

    private static Object invoke(@Nonnull Annotation a, @Nonnull String name) {
        try {
            return a.annotationType().getMethod(name).invoke(a);
        } catch (Throwable t) {
            return null;
        }
    }
}
