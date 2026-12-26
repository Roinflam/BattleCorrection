package pers.roinflam.battlecorrection.trace.stats;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import pers.roinflam.battlecorrection.trace.stats.DamageStats.Agg;
import pers.roinflam.battlecorrection.trace.stats.DamageStats.Base;
import pers.roinflam.battlecorrection.trace.stats.DamageStats.Cancel;
import pers.roinflam.battlecorrection.trace.stats.DamageStats.PlayerAgg;
import pers.roinflam.battlecorrection.trace.stats.DamageStats.Save;
import pers.roinflam.battlecorrection.trace.stats.DamageStats.Session;
import pers.roinflam.battlecorrection.trace.stats.DamageStats.Top;
import pers.roinflam.battlecorrection.trace.stats.DamageStats.Totals;

import javax.annotation.Nonnull;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 报告：json 放全部数据，txt 是给管理员看的摘要（各榜前 20）
 */
final class StatsReport {

    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    static final String LITE_SOURCE = "\u0000lite";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int TXT_ROWS = 20;
    private static final int PLAYER_ROWS = 15;
    private static final int PLAYER_SOURCES = 5;

    private StatsReport() {
    }

    @Nonnull
    static JsonObject json(@Nonnull Session s, @Nonnull String reason) {
        JsonObject o = new JsonObject();
        o.addProperty("format", 1);
        o.addProperty("start", time(s.startMillis));
        o.addProperty("end", time(s.endMillis));
        o.addProperty("seconds", (s.endMillis - s.startMillis) / 1000);
        o.addProperty("stoppedBy", reason);
        JsonObject cfg = new JsonObject();
        cfg.addProperty("minutes", s.minutes);
        cfg.addProperty("breakdownsPerSecond", s.perSecond);
        cfg.addProperty("topHits", s.topN);
        cfg.addProperty("maxEntries", s.maxEntries);
        cfg.addProperty("language", s.language);
        o.add("config", cfg);
        o.addProperty("records", s.records);
        o.addProperty("liteRecords", s.liteRecords);
        o.addProperty("incomplete", s.incomplete);
        o.addProperty("entries", s.entries);
        o.addProperty("overflow", s.overflow);

        JsonObject totals = new JsonObject();
        totals.add("dealtToMobs", totals(s.pve));
        totals.add("dealtToPlayers", totals(s.pvp));
        totals.add("takenFromMobs", totals(s.fromMob));
        totals.add("takenFromPlayers", totals(s.fromPlayer));
        totals.add("takenFromEnvironment", totals(s.fromEnv));
        o.add("totals", totals);

        o.add("bonus", aggs(s.bonus, Integer.MAX_VALUE));
        o.add("reduction", aggs(s.reduce, Integer.MAX_VALUE));
        o.add("incomingBonus", aggs(s.incoming, Integer.MAX_VALUE));

        JsonArray attacks = new JsonArray();
        for (Map.Entry<String, Base> e : sorted(s.attacks, (a, b) -> Double.compare(b.fin, a.fin))) {
            JsonObject a = new JsonObject();
            a.addProperty("source", name(e.getKey()));
            a.addProperty("count", e.getValue().count);
            a.addProperty("entry", round(e.getValue().entry));
            a.addProperty("final", round(e.getValue().fin));
            a.addProperty("average", round(e.getValue().fin / Math.max(1, e.getValue().count)));
            a.addProperty("max", round(e.getValue().max));
            attacks.add(a);
        }
        o.add("attackSources", attacks);

        o.add("cancelsTaken", cancels(s.cancelsTaken));
        o.add("cancelsDealt", cancels(s.cancelsDealt));

        JsonArray saves = new JsonArray();
        for (Map.Entry<String, Save> e : sorted(s.saves, (a, b) -> Long.compare(b.count, a.count))) {
            Save v = e.getValue();
            String key = e.getKey();
            int sep = key.indexOf('\u0000');
            JsonObject a = new JsonObject();
            a.addProperty("saver", sep >= 0 && !key.equals(DamageStats.OVERFLOW) ? key.substring(sep + 1) : name(key));
            a.addProperty("kind", v.kind);
            a.addProperty("kindText", StatsText.tr("battlecorrection.stats.report.save." + v.kind));
            a.addProperty("count", v.count);
            a.addProperty("damage", round(v.damage));
            a.addProperty("overLethal", round(v.over));
            a.addProperty("where", v.where.isEmpty() ? StatsText.tr("battlecorrection.stats.report.unidentified") : v.where);
            JsonArray ex = new JsonArray();
            v.examples.forEach(ex::add);
            a.add("examples", ex);
            saves.add(a);
        }
        o.add("saves", saves);

        JsonArray players = new JsonArray();
        List<Map.Entry<UUID, PlayerAgg>> ps = new ArrayList<>(s.players.entrySet());
        ps.sort((a, b) -> Double.compare(b.getValue().dealt.fin, a.getValue().dealt.fin));
        for (Map.Entry<UUID, PlayerAgg> e : ps) {
            PlayerAgg p = e.getValue();
            JsonObject a = new JsonObject();
            a.addProperty("name", p.name);
            a.addProperty("uuid", e.getKey().toString());
            a.add("dealt", totals(p.dealt));
            a.add("taken", totals(p.taken));
            a.addProperty("saves", p.saves);
            a.add("bonus", aggs(p.bonus, 50));
            a.add("reduction", aggs(p.reduce, 50));
            players.add(a);
        }
        o.add("players", players);

        List<Top> tops = new ArrayList<>(s.top);
        tops.sort((a, b) -> Float.compare(b.value(), a.value()));
        JsonArray top = new JsonArray();
        tops.forEach(t -> top.add(t.data()));
        o.add("topHits", top);
        return o;
    }

    @Nonnull
    static String txt(@Nonnull JsonObject o) {
        StringBuilder sb = new StringBuilder();
        line(sb, tr("title"));
        line(sb, tr("period", o.get("start").getAsString(), o.get("end").getAsString(),
                num(o.get("seconds").getAsLong() / 60.0), tr("stopped." + o.get("stoppedBy").getAsString())));
        sb.append('\n');

        line(sb, tr("section.totals"));
        JsonObject t = o.getAsJsonObject("totals");
        line(sb, tr("totals.dealt", count(t, "dealtToMobs"), sum(t, "dealtToMobs"), count(t, "dealtToPlayers"), sum(t, "dealtToPlayers")));
        line(sb, tr("totals.taken", count(t, "takenFromMobs"), sum(t, "takenFromMobs"), count(t, "takenFromPlayers"),
                sum(t, "takenFromPlayers"), count(t, "takenFromEnvironment"), sum(t, "takenFromEnvironment")));
        line(sb, tr("totals.records", o.get("records").getAsLong(), o.get("liteRecords").getAsLong(), o.get("incomplete").getAsLong()));
        if (o.get("overflow").getAsBoolean()) {
            line(sb, tr("totals.overflow", o.getAsJsonObject("config").get("maxEntries").getAsInt()));
        }
        sb.append('\n');

        line(sb, tr("section.bonus", TXT_ROWS));
        aggRows(sb, o.getAsJsonArray("bonus"), "row.bonus", TXT_ROWS);
        sb.append('\n');
        line(sb, tr("section.reduction", TXT_ROWS));
        aggRows(sb, o.getAsJsonArray("reduction"), "row.reduction", TXT_ROWS);
        sb.append('\n');
        line(sb, tr("section.attacks", TXT_ROWS));
        int i = 0;
        for (JsonElement e : o.getAsJsonArray("attackSources")) {
            if (i >= TXT_ROWS) {
                break;
            }
            JsonObject a = e.getAsJsonObject();
            line(sb, tr("row.attack", ++i, a.get("source").getAsString(), a.get("count").getAsLong(), num(a.get("final").getAsDouble()),
                    num(a.get("average").getAsDouble()), num(a.get("max").getAsDouble())));
        }
        none(sb, i);
        sb.append('\n');

        line(sb, tr("section.cancels_taken"));
        cancelRows(sb, o.getAsJsonArray("cancelsTaken"));
        line(sb, tr("section.cancels_dealt"));
        cancelRows(sb, o.getAsJsonArray("cancelsDealt"));
        sb.append('\n');

        line(sb, tr("section.saves"));
        i = 0;
        for (JsonElement e : o.getAsJsonArray("saves")) {
            if (i >= TXT_ROWS) {
                break;
            }
            JsonObject a = e.getAsJsonObject();
            line(sb, tr("row.save", ++i, a.get("saver").getAsString(), a.get("kindText").getAsString(), a.get("count").getAsLong(),
                    num(a.get("overLethal").getAsDouble()), a.get("where").getAsString()));
        }
        none(sb, i);
        sb.append('\n');

        line(sb, tr("section.players", PLAYER_ROWS));
        i = 0;
        for (JsonElement e : o.getAsJsonArray("players")) {
            if (i >= PLAYER_ROWS) {
                break;
            }
            JsonObject p = e.getAsJsonObject();
            JsonObject d = p.getAsJsonObject("dealt");
            JsonObject k = p.getAsJsonObject("taken");
            line(sb, tr("row.player", ++i, p.get("name").getAsString(), d.get("hits").getAsLong(), num(d.get("final").getAsDouble()),
                    num(d.get("max").getAsDouble()), k.get("hits").getAsLong(), num(k.get("final").getAsDouble())));
            int j = 0;
            for (JsonElement b : p.getAsJsonArray("bonus")) {
                if (j++ >= PLAYER_SOURCES) {
                    break;
                }
                JsonObject a = b.getAsJsonObject();
                line(sb, tr("row.player_source", a.get("source").getAsString(), num(a.get("total").getAsDouble()), a.get("count").getAsLong()));
            }
        }
        none(sb, i);
        sb.append('\n');

        JsonArray top = o.getAsJsonArray("topHits");
        line(sb, tr("section.top", top.size()));
        i = 0;
        for (JsonElement e : top) {
            JsonObject h = e.getAsJsonObject();
            String weapon = h.has("weapon") && h.getAsJsonObject("weapon").has("name")
                    ? tr("weapon", h.getAsJsonObject("weapon").get("name").getAsString(), h.getAsJsonObject("weapon").get("id").getAsString())
                    : tr("none_weapon");
            line(sb, tr("row.top", ++i, h.get("attacker").getAsString(), h.get("victim").getAsString(), num(h.get("final").getAsDouble()),
                    h.get("source").getAsString().isEmpty() ? h.get("damageType").getAsString() : h.get("source").getAsString(), weapon));
        }
        none(sb, i);
        sb.append('\n');
        line(sb, tr("footer"));
        return sb.toString();
    }

    @Nonnull
    private static JsonObject totals(@Nonnull Totals t) {
        JsonObject o = new JsonObject();
        o.addProperty("hits", t.hits);
        o.addProperty("lite", t.lite);
        o.addProperty("canceled", t.canceled);
        o.addProperty("entry", round(t.entry));
        o.addProperty("final", round(t.fin));
        o.addProperty("dealt", round(t.dealt));
        o.addProperty("max", round(t.max));
        return o;
    }

    @Nonnull
    private static JsonArray aggs(@Nonnull Map<String, Agg> map, int limit) {
        JsonArray out = new JsonArray();
        for (Map.Entry<String, Agg> e : sorted(map, (a, b) -> Double.compare(b.total, a.total))) {
            if (out.size() >= limit) {
                break;
            }
            Agg a = e.getValue();
            JsonObject o = new JsonObject();
            o.addProperty("source", name(e.getKey()));
            o.addProperty("count", a.count);
            o.addProperty("total", round(a.total));
            o.addProperty("average", round(a.total / Math.max(1, a.count)));
            o.addProperty("averageRatio", a.ratioN > 0 ? round4(a.ratioSum / a.ratioN) : null);
            o.addProperty("max", round(a.max));
            o.addProperty("pvpCount", a.pvpCount);
            o.addProperty("pvpTotal", round(a.pvpTotal));
            out.add(o);
        }
        return out;
    }

    @Nonnull
    private static JsonArray cancels(@Nonnull Map<String, Cancel> map) {
        JsonArray out = new JsonArray();
        for (Map.Entry<String, Cancel> e : sorted(map, (a, b) -> Long.compare(b.count, a.count))) {
            JsonObject o = new JsonObject();
            o.addProperty("by", name(e.getKey()));
            o.addProperty("count", e.getValue().count);
            o.addProperty("lethal", e.getValue().lethal);
            if (!e.getValue().where.isEmpty()) {
                o.addProperty("where", e.getValue().where);
            }
            out.add(o);
        }
        return out;
    }

    private static void aggRows(@Nonnull StringBuilder sb, @Nonnull JsonArray rows, @Nonnull String key, int limit) {
        int i = 0;
        for (JsonElement e : rows) {
            if (i >= limit) {
                break;
            }
            JsonObject a = e.getAsJsonObject();
            JsonElement ratio = a.get("averageRatio");
            line(sb, tr(key, ++i, a.get("source").getAsString(), a.get("count").getAsLong(), num(a.get("total").getAsDouble()),
                    ratio == null || ratio.isJsonNull() ? "-" : num4(ratio.getAsDouble()), num(a.get("max").getAsDouble())));
        }
        none(sb, i);
    }

    private static void cancelRows(@Nonnull StringBuilder sb, @Nonnull JsonArray rows) {
        int i = 0;
        for (JsonElement e : rows) {
            if (i >= TXT_ROWS) {
                break;
            }
            JsonObject a = e.getAsJsonObject();
            line(sb, tr("row.cancel", ++i, a.get("by").getAsString(), a.get("count").getAsLong(), a.get("lethal").getAsLong()));
        }
        none(sb, i);
    }

    private static void none(@Nonnull StringBuilder sb, int rows) {
        if (rows == 0) {
            line(sb, tr("none"));
        }
    }

    @Nonnull
    private static <V> List<Map.Entry<String, V>> sorted(@Nonnull Map<String, V> map, @Nonnull Comparator<V> cmp) {
        List<Map.Entry<String, V>> list = new ArrayList<>(map.entrySet());
        list.sort((a, b) -> cmp.compare(a.getValue(), b.getValue()));
        return list;
    }

    @Nonnull
    private static String name(@Nonnull String key) {
        if (key.equals(DamageStats.OVERFLOW)) {
            return tr("overflow_source");
        }
        if (key.equals(LITE_SOURCE)) {
            return tr("lite_source");
        }
        return key;
    }

    private static long count(@Nonnull JsonObject t, @Nonnull String k) {
        return t.getAsJsonObject(k).get("hits").getAsLong();
    }

    @Nonnull
    private static String sum(@Nonnull JsonObject t, @Nonnull String k) {
        return num(t.getAsJsonObject(k).get("final").getAsDouble());
    }

    @Nonnull
    private static String tr(@Nonnull String key, Object... args) {
        return StatsText.tr("battlecorrection.stats.report." + key, args);
    }

    private static void line(@Nonnull StringBuilder sb, @Nonnull String s) {
        sb.append(s).append('\n');
    }

    @Nonnull
    private static String time(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()).format(TIME);
    }

    // 放大后超过 Long.MAX_VALUE 时，Math.round 会截断原值。
    private static double round(double v) {
        return !Double.isFinite(v) || Math.abs(v) >= 1e13 ? v : Math.round(v * 100.0) / 100.0;
    }

    private static double round4(double v) {
        return !Double.isFinite(v) || Math.abs(v) >= 1e11 ? v : Math.round(v * 10000.0) / 10000.0;
    }

    @Nonnull
    static String num(double v) {
        if (Math.abs(v) >= 1.0E6) {
            return String.format(Locale.ROOT, "%.3g", v);
        }
        String s = String.format(Locale.ROOT, "%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    @Nonnull
    private static String num4(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v);
        return s.endsWith(".00") ? s.substring(0, s.length() - 3) : s;
    }
}
