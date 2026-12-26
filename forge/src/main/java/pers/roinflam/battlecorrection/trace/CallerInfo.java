package pers.roinflam.battlecorrection.trace;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantment;
import pers.roinflam.battlecorrection.bus.Event;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 从调用栈里找出「是谁调的」：第一个不属于原版 / Forge / 本追踪器的栈帧
 */
public final class CallerInfo {

    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final String SELF_PACKAGE = "pers.roinflam.battlecorrection.trace.";
    private static final String SELF_MIXIN_PACKAGE = "pers.roinflam.battlecorrection.mixin.trace.";
    // 本模组的监听挂在自己的总线上，栈上在监听和 Forge 事件之间隔着总线、转发器和事件包装，这些帧不是「谁改的」。
    // event 包里也有监听类，不能按包名跳，事件类按类型认
    private static final String BUS_PACKAGE = "pers.roinflam.battlecorrection.bus.";
    private static final String FORWARD_PACKAGE = "pers.roinflam.battlecorrection.forge.forward.";

    private static final Map<Class<?>, Optional<Component>> OBJECT_NAMES = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Map<String, Optional<String>>> PRIORITIES = new ConcurrentHashMap<>();

    /**
     * @param owner     所属模组 / 插件
     * @param className 完整类名（悬停提示里用）
     * @param method    方法名
     * @param object    调用者类对应的附魔 / 效果 / 物品名字，找不到为 null
     */
    public record Caller(@Nonnull ModNames.Owner owner, @Nonnull String className, @Nonnull String method,
                         @Nullable Component object) {

        @Nonnull
        public String where() {
            return className + "#" + method;
        }
    }

    public static final Caller VANILLA = new Caller(ModNames.VANILLA_OWNER, "net.minecraft", "-", null);
    /**
     * 这一刻查来源的时间用完了，没有走栈
     */
    public static final Caller SKIPPED = new Caller(ModNames.SKIPPED_OWNER, "-", "-", null);

    private CallerInfo() {
    }

    /**
     * 找第一个模组 / 插件栈帧；全是原版就返回原版里最近的那一帧
     */
    @Nonnull
    public static Caller find() {
        if (!TraceBudget.available()) {
            DamageTracer.lookupSkipped();
            return SKIPPED;
        }
        long t0 = System.nanoTime();
        try {
            return walkCaller();
        } finally {
            TraceBudget.charge(t0);
        }
    }

    @Nonnull
    private static Caller walkCaller() {
        return WALKER.walk(frames -> {
            StackWalker.StackFrame firstVanilla = null;
            for (StackWalker.StackFrame frame : (Iterable<StackWalker.StackFrame>) frames::iterator) {
                Class<?> c = frame.getDeclaringClass();
                String name = c.getName();
                if (name.startsWith(SELF_PACKAGE) || name.startsWith(SELF_MIXIN_PACKAGE) || isRelay(c, name)) {
                    continue;
                }
                // 到服务端主循环为止：再往下是代跑任务队列、驱动 tick 的东西，不是这次伤害的发起者
                if (net.minecraft.server.MinecraftServer.class.isAssignableFrom(c)) {
                    break;
                }
                ModNames.Owner owner = ModNames.ofClass(c);
                if (owner.vanilla()) {
                    if (firstVanilla == null && !name.startsWith("java.") && !name.startsWith("jdk.")
                            && !name.startsWith("net.minecraftforge.eventbus")) {
                        firstVanilla = frame;
                    }
                    continue;
                }
                return new Caller(owner, name, frame.getMethodName(), objectName(c));
            }
            if (firstVanilla != null) {
                return new Caller(ModNames.VANILLA_OWNER, firstVanilla.getClassName(), firstVanilla.getMethodName(), null);
            }
            return VANILLA;
        });
    }

    private static boolean isRelay(Class<?> c, String name) {
        return name.startsWith(BUS_PACKAGE) || name.startsWith(FORWARD_PACKAGE) || Event.class.isAssignableFrom(c);
    }

    /**
     * setHealth 的直接调用方：owner 不为 null 是模组 / 插件自己的类调的；为 null 时 handler 表示调用方是并进原版类的 mixin 方法
     */
    public record Direct(@Nullable ModNames.Owner owner, boolean handler) {
    }

    @Nonnull
    public static Direct setHealthCaller() {
        return WALKER.walk(frames -> {
            boolean afterSet = false;
            for (StackWalker.StackFrame frame : (Iterable<StackWalker.StackFrame>) frames::iterator) {
                String m = frame.getMethodName();
                if (!afterSet) {
                    afterSet = m.equals("setHealth") || m.equals("m_21153_");
                    continue;
                }
                Class<?> c = frame.getDeclaringClass();
                ModNames.Owner owner = ModNames.ofClass(c);
                if (!owner.vanilla() && !c.getName().startsWith(SELF_PACKAGE)) {
                    return new Direct(owner, false);
                }
                return new Direct(null, m.indexOf('$') >= 0);
            }
            return new Direct(null, false);
        });
    }

    /**
     * setHealth 的直接调用方那一帧。mixin 并进原版类的方法归属是原版，方法名里带 $
     */
    @Nonnull
    public static Caller setHealthFrame() {
        return WALKER.walk(frames -> {
            boolean afterSet = false;
            for (StackWalker.StackFrame frame : (Iterable<StackWalker.StackFrame>) frames::iterator) {
                String m = frame.getMethodName();
                if (!afterSet) {
                    afterSet = m.equals("setHealth") || m.equals("m_21153_");
                    continue;
                }
                Class<?> c = frame.getDeclaringClass();
                return new Caller(ModNames.ofClass(c), c.getName(), m, null);
            }
            return VANILLA;
        });
    }

    /**
     * 受击实体自己覆写了 hurt、在 super.hurt 之前改了数值：找栈上那一帧
     */
    @Nullable
    public static Caller findHurtOverride(@Nonnull LivingEntity victim) {
        if (!TraceBudget.available()) {
            return null;
        }
        long t0 = System.nanoTime();
        try {
            return walkHurtOverride(victim.getClass());
        } finally {
            TraceBudget.charge(t0);
        }
    }

    @Nullable
    private static Caller walkHurtOverride(@Nonnull Class<?> victimClass) {
        return WALKER.walk(frames -> {
            for (StackWalker.StackFrame frame : (Iterable<StackWalker.StackFrame>) frames::iterator) {
                Class<?> c = frame.getDeclaringClass();
                String m = frame.getMethodName();
                if (!(m.equals("hurt") || m.equals("m_6469_")) || !LivingEntity.class.isAssignableFrom(c)
                        || !c.isAssignableFrom(victimClass)) {
                    continue;
                }
                ModNames.Owner owner = ModNames.ofClass(c);
                if (!owner.vanilla()) {
                    return new Caller(owner, c.getName(), m, null);
                }
            }
            return null;
        });
    }

    /**
     * 插件改 EntityDamageEvent 时，从栈上找带 @EventHandler 的那个插件方法，读它注册的优先级；找不到为 null
     */
    @Nullable
    public static String bukkitPriority() {
        if (!TraceBudget.available()) {
            return null;
        }
        long t0 = System.nanoTime();
        try {
            return walkBukkitPriority();
        } finally {
            TraceBudget.charge(t0);
        }
    }

    @Nullable
    private static String walkBukkitPriority() {
        return WALKER.walk(frames -> {
            for (StackWalker.StackFrame frame : (Iterable<StackWalker.StackFrame>) frames::iterator) {
                Class<?> c = frame.getDeclaringClass();
                if (!ModNames.ofClass(c).plugin()) {
                    continue;
                }
                String p = handlerPriority(c, frame.getMethodName());
                if (p != null) {
                    return p;
                }
            }
            return null;
        });
    }

    @Nullable
    private static String handlerPriority(@Nonnull Class<?> c, @Nonnull String method) {
        return PRIORITIES.computeIfAbsent(c, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(method, m -> Optional.ofNullable(readPriority(c, m))).orElse(null);
    }

    @Nullable
    private static String readPriority(@Nonnull Class<?> c, @Nonnull String method) {
        try {
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(method)) {
                    continue;
                }
                for (java.lang.annotation.Annotation a : m.getDeclaredAnnotations()) {
                    if (a.annotationType().getName().equals("org.bukkit.event.EventHandler")) {
                        return String.valueOf(a.annotationType().getMethod("priority").invoke(a));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 监听器写在附魔 / 效果 / 物品类里时，拿它的名字给玩家看
     */
    @Nullable
    private static Component objectName(@Nonnull Class<?> c) {
        return OBJECT_NAMES.computeIfAbsent(c, CallerInfo::lookupObject).orElse(null);
    }

    @Nonnull
    private static Optional<Component> lookupObject(@Nonnull Class<?> c) {
        try {
            if (Enchantment.class.isAssignableFrom(c)) {
                for (Enchantment e : BuiltInRegistries.ENCHANTMENT) {
                    if (e.getClass() == c) {
                        return Optional.of(Component.translatable(e.getDescriptionId()));
                    }
                }
            } else if (MobEffect.class.isAssignableFrom(c)) {
                for (MobEffect e : BuiltInRegistries.MOB_EFFECT) {
                    if (e.getClass() == c) {
                        return Optional.of(e.getDisplayName());
                    }
                }
            } else if (Item.class.isAssignableFrom(c)) {
                for (Item i : BuiltInRegistries.ITEM) {
                    if (i.getClass() == c) {
                        return Optional.of(Component.translatable(i.getDescriptionId()));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return Optional.empty();
    }
}
