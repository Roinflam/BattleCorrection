package pers.roinflam.battlecorrection.trace.compat;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 读别的模组的字段、调它们的方法。这几个模组都是可选的，编译时不依赖它们，找不到就返回 null，调用方退回不拆明细
 */
final class Refl {

    private static final Map<String, Optional<Class<?>>> CLASSES = new ConcurrentHashMap<>();
    private static final Map<String, Optional<Method>> METHODS = new ConcurrentHashMap<>();
    private static final Map<String, Optional<Field>> FIELDS = new ConcurrentHashMap<>();

    private Refl() {
    }

    @Nullable
    static Class<?> cls(@Nonnull String name) {
        return CLASSES.computeIfAbsent(name, n -> {
            try {
                return Optional.of(Class.forName(n, false, Refl.class.getClassLoader()));
            } catch (Throwable t) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    static boolean isA(@Nullable Object o, @Nonnull String className) {
        Class<?> c = cls(className);
        return o != null && c != null && c.isInstance(o);
    }

    @Nullable
    static Object call(@Nullable Object target, @Nonnull String method, Object... args) {
        if (target == null) {
            return null;
        }
        return invoke(target.getClass(), target, method, args);
    }

    @Nullable
    static Object callStatic(@Nonnull String className, @Nonnull String method, Object... args) {
        Class<?> c = cls(className);
        return c == null ? null : invoke(c, null, method, args);
    }

    @Nullable
    private static Object invoke(@Nonnull Class<?> owner, @Nullable Object target, @Nonnull String method, Object[] args) {
        Method m = METHODS.computeIfAbsent(owner.getName() + "#" + method + "/" + args.length,
                k -> Optional.ofNullable(findMethod(owner, method, args.length, target == null))).orElse(null);
        if (m == null) {
            return null;
        }
        try {
            return m.invoke(target, args);
        } catch (Throwable t) {
            return null;
        }
    }

    @Nullable
    private static Method findMethod(@Nonnull Class<?> owner, @Nonnull String name, int argc, boolean isStatic) {
        // 专用服上有的类签名里带客户端类，列方法会抛 NoClassDefFoundError，跳过那一层接着往父类找
        for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                for (Method m : c.getMethods()) {
                    if (matches(m, name, argc, isStatic)) {
                        return m;
                    }
                }
                break;
            } catch (LinkageError ignored) {
            }
        }
        for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                for (Method m : c.getDeclaredMethods()) {
                    if (matches(m, name, argc, isStatic)) {
                        m.setAccessible(true);
                        return m;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static boolean matches(@Nonnull Method m, @Nonnull String name, int argc, boolean isStatic) {
        return m.getName().equals(name) && m.getParameterCount() == argc && Modifier.isStatic(m.getModifiers()) == isStatic;
    }

    @Nullable
    static Object get(@Nullable Object target, @Nonnull String field) {
        if (target == null) {
            return null;
        }
        return read(target.getClass(), target, field);
    }

    @Nullable
    static Object getStatic(@Nonnull String className, @Nonnull String field) {
        Class<?> c = cls(className);
        return c == null ? null : read(c, null, field);
    }

    @Nullable
    private static Object read(@Nonnull Class<?> owner, @Nullable Object target, @Nonnull String field) {
        Field f = FIELDS.computeIfAbsent(owner.getName() + "." + field, k -> {
            for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
                try {
                    Field found = c.getDeclaredField(field);
                    found.setAccessible(true);
                    return Optional.of(found);
                } catch (Throwable ignored) {
                }
            }
            return Optional.empty();
        }).orElse(null);
        if (f == null) {
            return null;
        }
        try {
            return f.get(target);
        } catch (Throwable t) {
            return null;
        }
    }

    static float num(@Nullable Object o, float fallback) {
        return o instanceof Number n ? n.floatValue() : fallback;
    }

    /**
     * ForgeConfigSpec 的配置值（DoubleValue 之类），读不到给 fallback
     */
    static float config(@Nonnull String className, @Nonnull String field, float fallback) {
        return num(call(getStatic(className, field), "get"), fallback);
    }
}
