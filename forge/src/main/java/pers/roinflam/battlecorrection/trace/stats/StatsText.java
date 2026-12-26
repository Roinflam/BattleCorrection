package pers.roinflam.battlecorrection.trace.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 把流水里的文字组件转成报告里的字符串。服务端只有英文语言文件，报告语言不是英文时从各模组 jar 里读对应的语言文件，
 * 没有译名的（原版物品等）退回服务端的英文。
 * <p>
 * 来源名作汇总键时把参数里的数字换成 N，「护甲 12 点」「护甲 15 点」才会并成同一项。
 */
final class StatsText {

    private static final Pattern FORMAT = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%])");
    private static final Pattern NUMBER = Pattern.compile("[×x+\\-]?\\d[\\d.,]*(?:[eE][+\\-]?\\d+)?%?");
    private static final Pattern FORMAT_CODE = Pattern.compile("§.?");
    // 「等 3 个模组」跟着嫌疑名单走，名单一样个数就一样，换成 N 反而看不懂
    private static final java.util.Set<String> KEEP_ARGS = java.util.Set.of("battlecorrection.trace.who.more");

    private static volatile Map<String, String> lang = Map.of();
    private static volatile String loaded = "";
    @Nullable
    private static Thread loader;

    private static final Map<Component, String> KEY_CACHE = new HashMap<>();
    private static final int KEY_CACHE_MAX = 8192;

    private StatsText() {
    }

    /**
     * 后台读语言文件，读完之前用英文
     */
    static synchronized void load(@Nonnull String code) {
        String c = code.toLowerCase(Locale.ROOT);
        if (c.equals(loaded)) {
            return;
        }
        synchronized (KEY_CACHE) {
            KEY_CACHE.clear();
        }
        loaded = c;
        Thread t = new Thread(() -> lang = read(c), "BattleCorrection damage stats language");
        t.setDaemon(true);
        t.start();
        loader = t;
    }

    static boolean ready() {
        Thread t = loader;
        return t == null || !t.isAlive();
    }

    @Nonnull
    private static Map<String, String> read(@Nonnull String code) {
        Map<String, String> out = new HashMap<>();
        try {
            for (IModFileInfo info : ModList.get().getModFiles()) {
                for (IModInfo mod : info.getMods()) {
                    Path p = info.getFile().findResource("assets", mod.getModId(), "lang", code + ".json");
                    if (!Files.isRegularFile(p)) {
                        continue;
                    }
                    try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                        JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
                        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                            if (e.getValue().isJsonPrimitive()) {
                                out.putIfAbsent(e.getKey(), e.getValue().getAsString());
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static volatile String ownCode = "";
    private static volatile Map<String, String> own = Map.of();

    /**
     * 旧版客户端可能缺少语言键，用报告语言的原文兜底。
     */
    @Nonnull
    static Component message(@Nonnull String code, @Nonnull String key, Object... args) {
        String c = code.toLowerCase(Locale.ROOT);
        if (!c.equals(ownCode)) {
            Map<String, String> m = new HashMap<>();
            try (var in = StatsText.class.getResourceAsStream("/assets/battlecorrection/lang/" + c + ".json")) {
                if (in != null) {
                    JsonObject o = JsonParser.parseReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                        if (e.getValue().isJsonPrimitive()) {
                            m.put(e.getKey(), e.getValue().getAsString());
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            own = m;
            ownCode = c;
        }
        String fallback = own.get(key);
        return Component.translatableWithFallback(key, fallback != null ? fallback : Language.getInstance().getOrDefault(key), args);
    }

    @Nonnull
    static String tr(@Nonnull String key, Object... args) {
        return strip(format(template(key, key), args, false));
    }

    @Nonnull
    private static String strip(@Nonnull String s) {
        return s.indexOf('§') < 0 ? s : FORMAT_CODE.matcher(s).replaceAll("");
    }

    @Nonnull
    static String text(@Nullable Component c) {
        if (c == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        append(sb, c, false);
        return strip(sb.toString());
    }

    /**
     * 汇总键：数字参数换成 N
     */
    @Nonnull
    static String key(@Nonnull Component c) {
        synchronized (KEY_CACHE) {
            String hit = KEY_CACHE.get(c);
            if (hit != null) {
                return hit;
            }
        }
        StringBuilder sb = new StringBuilder();
        append(sb, c, true);
        String s = strip(sb.toString());
        synchronized (KEY_CACHE) {
            if (KEY_CACHE.size() >= KEY_CACHE_MAX) {
                KEY_CACHE.clear();
            }
            KEY_CACHE.put(c, s);
        }
        return s;
    }

    private static void append(@Nonnull StringBuilder sb, @Nonnull Component c, boolean keyMode) {
        if (c.getContents() instanceof LiteralContents lit) {
            sb.append(lit.text());
        } else if (c.getContents() instanceof TranslatableContents t) {
            String fallback = t.getFallback() != null ? t.getFallback() : t.getKey();
            sb.append(format(template(t.getKey(), fallback), t.getArgs(), keyMode && !KEEP_ARGS.contains(t.getKey())));
        } else {
            sb.append(MutableComponent.create(c.getContents()).getString());
        }
        for (Component sib : c.getSiblings()) {
            append(sb, sib, keyMode);
        }
    }

    @Nonnull
    private static String template(@Nonnull String key, @Nonnull String fallback) {
        String v = lang.get(key);
        return v != null ? v : Language.getInstance().getOrDefault(key, fallback);
    }

    @Nonnull
    private static String format(@Nonnull String fmt, @Nonnull Object[] args, boolean keyMode) {
        Matcher m = FORMAT.matcher(fmt);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        int next = 0;
        while (m.find()) {
            sb.append(fmt, last, m.start());
            last = m.end();
            if (m.group(2).equals("%")) {
                sb.append('%');
                continue;
            }
            int idx = m.group(1) != null ? Integer.parseInt(m.group(1)) - 1 : next++;
            if (idx >= 0 && idx < args.length) {
                sb.append(arg(args[idx], keyMode));
            }
        }
        sb.append(fmt, last, fmt.length());
        return sb.toString();
    }

    @Nonnull
    private static String arg(@Nullable Object o, boolean keyMode) {
        if (o instanceof Component c) {
            StringBuilder sb = new StringBuilder();
            append(sb, c, keyMode);
            return sb.toString();
        }
        String s = String.valueOf(o);
        return keyMode && NUMBER.matcher(s).matches() ? "N" : s;
    }
}
