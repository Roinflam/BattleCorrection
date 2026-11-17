package pers.roinflam.battlecorrection.trace;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import pers.roinflam.battlecorrection.config.ConfigBattle;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 类、命名空间 → 模组显示名
 */
public final class ModNames {

    public static final String VANILLA = "minecraft";

    /**
     * 一个类归谁：模组、服务器插件，或者原版 / Forge 本体
     */
    public record Owner(@Nonnull String id, @Nonnull String display, boolean vanilla, boolean plugin) {

        @Nonnull
        public Component name() {
            if (vanilla) {
                return Component.translatable("battlecorrection.trace.who.vanilla");
            }
            if (plugin) {
                return Component.translatable("battlecorrection.trace.who.plugin_named", display);
            }
            // 自己的 jar 名没有中文前缀，mods.toml 里又是英文名
            if ("battlecorrection".equals(id)) {
                return Component.translatable("battlecorrection.trace.who.self");
            }
            // 英文名的模组（jar 名没带中文前缀）可以在语言文件里补译名，没有就照原样
            if (display.chars().noneMatch(ch -> Character.UnicodeScript.of(ch) == Character.UnicodeScript.HAN)) {
                return Component.translatableWithFallback("battlecorrection.trace.modname." + id, display);
            }
            return Component.literal(display);
        }
    }

    private static final Set<String> GENERIC_TAGS = Set.of("前置", "前置库", "前置模组", "依赖", "依赖库", "库", "核心", "附属", "优化", "客户端", "服务端", "lib", "Lib", "API");

    public static final Owner VANILLA_OWNER = new Owner(VANILLA, "Minecraft", true, false);
    private static final Owner UNKNOWN_OWNER = new Owner("?", "?", false, false);

    private static final Map<Class<?>, Owner> BY_CLASS = new ConcurrentHashMap<>();
    private static final Map<String, Owner> BY_MIXIN = new ConcurrentHashMap<>();
    private static volatile Map<String, Owner> byModule;

    private ModNames() {
    }

    private static Map<String, Owner> modules() {
        Map<String, Owner> map = byModule;
        if (map != null) {
            return map;
        }
        map = new HashMap<>();
        for (IModFileInfo info : ModList.get().getModFiles()) {
            try {
                String module = info.getFile().getSecureJar().name();
                map.put(module, ownerOf(info));
            } catch (Throwable ignored) {
            }
        }
        byModule = map;
        return map;
    }

    @Nonnull
    private static Owner ownerOf(@Nonnull IModFileInfo info) {
        if (info.getMods().isEmpty()) {
            return UNKNOWN_OWNER;
        }
        IModInfo mod = info.getMods().get(0);
        String id = mod.getModId();
        boolean vanilla = VANILLA.equals(id) || "forge".equals(id);
        return new Owner(id, displayName(id, info), vanilla, false);
    }

    /**
     * 玩家认得的名字：配置里手动指定的 → jar 文件名开头方括号里的（整合包常把中文名写在这里）→ mods.toml 的显示名 → modid
     */
    @Nonnull
    public static String displayName(@Nonnull String modId, @Nullable IModFileInfo info) {
        try {
            for (String line : ConfigBattle.DAMAGE_TRACE_MOD_NAMES.get()) {
                int eq = line.indexOf('=');
                if (eq > 0 && line.substring(0, eq).trim().equals(modId)) {
                    String v = line.substring(eq + 1).trim();
                    if (!v.isEmpty()) {
                        return v;
                    }
                }
            }
        } catch (Throwable ignored) {
            // 配置还没加载
        }
        if (info != null) {
            try {
                String file = info.getFile().getFileName();
                if (file.startsWith("[") || file.startsWith("【")) {
                    int end = file.indexOf(file.charAt(0) == '[' ? ']' : '】');
                    String tag = end > 1 ? file.substring(1, end).trim() : "";
                    // 整合包也拿方括号标分类（[前置]），这种不是名字
                    if (!tag.isEmpty() && !GENERIC_TAGS.contains(tag)) {
                        return tag;
                    }
                }
            } catch (Throwable ignored) {
            }
            for (IModInfo m : info.getMods()) {
                if (m.getModId().equals(modId) && !m.getDisplayName().isBlank()) {
                    return m.getDisplayName();
                }
            }
        }
        return modId;
    }

    /**
     * 命名空间（物品、伤害类型、实体的 id 前缀）对应的模组
     */
    @Nonnull
    public static Owner ofNamespace(@Nullable String namespace) {
        if (namespace == null || VANILLA.equals(namespace)) {
            return VANILLA_OWNER;
        }
        IModFileInfo file = ModList.get().getModFileById(namespace);
        if (file == null) {
            return new Owner(namespace, displayName(namespace, null), false, false);
        }
        return new Owner(namespace, displayName(namespace, file), "forge".equals(namespace), false);
    }

    @Nonnull
    public static Owner ofId(@Nullable ResourceLocation id) {
        return ofNamespace(id == null ? null : id.getNamespace());
    }

    @Nonnull
    public static Owner ofClass(@Nonnull Class<?> clazz) {
        return BY_CLASS.computeIfAbsent(clazz, ModNames::resolve);
    }

    @Nonnull
    private static Owner resolve(@Nonnull Class<?> clazz) {
        String name = clazz.getName();
        if (name.startsWith("java.") || name.startsWith("jdk.") || name.startsWith("sun.")) {
            return VANILLA_OWNER;
        }
        Module module = clazz.getModule();
        if (module.isNamed()) {
            Owner owner = modules().get(module.getName());
            if (owner != null) {
                return owner;
            }
        }
        Owner plugin = pluginOwner(clazz.getClassLoader());
        if (plugin != null) {
            return plugin;
        }
        // 开发环境里模组类可能不在具名模块里，退回按包名前缀猜
        if (name.startsWith("net.minecraft.") || name.startsWith("net.minecraftforge.") || name.startsWith("com.mojang.")
                || name.startsWith("org.bukkit.") || name.startsWith("org.spigotmc.") || name.startsWith("com.mohistmc.")) {
            return VANILLA_OWNER;
        }
        Owner byResource = byResource(name);
        return byResource != null ? byResource : new Owner(name, simplePackage(name), false, false);
    }

    /**
     * mixin 类不能直接加载，只能按类文件在哪个模组 jar 里找
     */
    @Nonnull
    public static Owner ofMixinClass(@Nonnull String className) {
        return BY_MIXIN.computeIfAbsent(className, n -> {
            Owner owner = byResource(n);
            return owner != null ? owner : new Owner(n, simplePackage(n), false, false);
        });
    }

    /**
     * 按类名去各模组 jar 里找原始的类文件（mixin 类读注解用）
     */
    @Nullable
    public static byte[] classBytes(@Nonnull String className) {
        String path = className.replace('.', '/') + ".class";
        for (IModFileInfo info : ModList.get().getModFiles()) {
            try {
                Path p = info.getFile().findResource(path);
                if (p != null && Files.exists(p)) {
                    return Files.readAllBytes(p);
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    @Nullable
    private static Owner byResource(@Nonnull String className) {
        String path = className.replace('.', '/') + ".class";
        for (IModFileInfo info : ModList.get().getModFiles()) {
            try {
                Path p = info.getFile().findResource(path);
                if (p != null && Files.exists(p)) {
                    return ownerOf(info);
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /**
     * Bukkit 插件的类由 PluginClassLoader 加载，插件名用反射取，免得直接引用 Bukkit 类
     */
    @Nullable
    private static Owner pluginOwner(@Nullable ClassLoader loader) {
        if (loader == null || !loader.getClass().getName().endsWith("PluginClassLoader")) {
            return null;
        }
        try {
            Object plugin = null;
            try {
                Method getPlugin = loader.getClass().getMethod("getPlugin");
                plugin = getPlugin.invoke(loader);
            } catch (NoSuchMethodException e) {
                Field field = loader.getClass().getDeclaredField("plugin");
                field.setAccessible(true);
                plugin = field.get(loader);
            }
            if (plugin != null) {
                String pluginName = String.valueOf(plugin.getClass().getMethod("getName").invoke(plugin));
                return new Owner("plugin:" + pluginName, pluginName, false, true);
            }
        } catch (Throwable ignored) {
        }
        return new Owner("plugin:?", "?", false, true);
    }

    @Nonnull
    private static String simplePackage(@Nonnull String className) {
        String[] parts = className.split("\\.");
        return parts.length >= 3 ? parts[parts.length - 3] : className;
    }
}
