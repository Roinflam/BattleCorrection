package pers.roinflam.battlecorrection.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;

/** 平台实现的查找：各平台模块在 META-INF/services 里登记，第一次用到时加载并缓存。 */
public final class Services {

    private static volatile Platform platform;
    private static volatile PlatformRegistry registry;
    private static volatile PlatformNetwork network;

    private Services() {
    }

    public static Platform platform() {
        Platform p = platform;
        if (p == null) {
            synchronized (Services.class) {
                p = platform;
                if (p == null) {
                    platform = p = load(Platform.class);
                }
            }
        }
        return p;
    }

    public static PlatformRegistry registry() {
        PlatformRegistry r = registry;
        if (r == null) {
            synchronized (Services.class) {
                r = registry;
                if (r == null) {
                    registry = r = load(PlatformRegistry.class);
                }
            }
        }
        return r;
    }

    public static PlatformNetwork network() {
        PlatformNetwork n = network;
        if (n == null) {
            synchronized (Services.class) {
                n = network;
                if (n == null) {
                    network = n = load(PlatformNetwork.class);
                }
            }
        }
        return n;
    }

    /**
     * 直接放进实现，不走 ServiceLoader。Fabric 上属性在模组入口之前就要注册，那时 ServiceLoader 未必找得到实现，
     * 由平台模块在最早的时机塞进来。已经有实现时不覆盖。
     */
    public static synchronized <T> void install(Class<T> type, T impl) {
        if (type == Platform.class && platform == null) {
            platform = (Platform) impl;
        } else if (type == PlatformRegistry.class && registry == null) {
            registry = (PlatformRegistry) impl;
        } else if (type == PlatformNetwork.class && network == null) {
            network = (PlatformNetwork) impl;
        }
    }

    /**
     * 新取一次实现，不经缓存。
     *
     * @throws IllegalStateException 没有实现、多于一个实现，或实现建不出来
     */
    public static <T> T load(Class<T> type) {
        List<T> found = new ArrayList<>(1);
        try {
            for (T impl : ServiceLoader.load(type, type.getClassLoader())) {
                found.add(impl);
            }
        } catch (ServiceConfigurationError | LinkageError e) {
            // LinkageError：实现类引用的类在这个进程里不存在（比如客户端实现被拿到专用服上）
            throw new IllegalStateException("平台实现建不出来：" + type.getName(), e);
        }
        if (found.isEmpty()) {
            throw new IllegalStateException("找不到平台实现：" + type.getName() + "（平台模块的 META-INF/services 里没有登记）");
        }
        if (found.size() > 1) {
            List<String> names = new ArrayList<>(found.size());
            for (T impl : found) {
                names.add(impl.getClass().getName());
            }
            throw new IllegalStateException("平台实现不止一个：" + type.getName() + " -> " + names);
        }
        return found.get(0);
    }
}
