package pers.roinflam.battlecorrection.client.trace;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import pers.roinflam.battlecorrection.client.editor.ItemEditorClient;
import pers.roinflam.battlecorrection.config.ConfigTraceHud;
import pers.roinflam.battlecorrection.trace.TraceRecord;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 客户端：收流水、存最近的记录给小面板和详情界面看
 */
public final class DamageTraceClient {

    public static final int MAX_RECORDS = 200;

    /**
     * 打开伤害流水界面，默认不绑键（整合包里模组多，免得撞键）
     */
    public static final KeyMapping KEY_OPEN = new KeyMapping("key.battlecorrection.damage_trace",
            KeyConflictContext.IN_GAME, InputConstants.UNKNOWN, ItemEditorClient.KEY_CATEGORY);


    private static final Deque<TraceRecord> RECORDS = new ArrayDeque<>();
    private static Component watching = Component.empty();
    private static int secondsLeft;
    private static long stateReceivedAt;

    private DamageTraceClient() {
    }

    @Nonnull
    public static List<TraceRecord> records() {
        return new ArrayList<>(RECORDS);
    }

    /**
     * 列表和面板要显示的记录：按攻击分组，新的一次在最上；组内根记录按发生先后，连锁伤害跟在引出它的那条下面。
     * 只看本次时，打出、受到、其他各只留最近一次攻击
     */
    @Nonnull
    public static List<TraceRecord> view() {
        boolean currentOnly = ConfigTraceHud.CURRENT_ATTACK_ONLY.get();
        Minecraft mc = Minecraft.getInstance();
        UUID self = mc.player != null ? mc.player.getUUID() : null;
        Map<Integer, List<TraceRecord>> groups = new LinkedHashMap<>();
        int[] latest = {-1, -1, -1};
        for (TraceRecord r : RECORDS) {
            int bucket = bucket(r, self);
            if (latest[bucket] < 0) {
                latest[bucket] = r.attackId;
            }
            if (currentOnly && latest[bucket] != r.attackId) {
                continue;
            }
            groups.computeIfAbsent(r.attackId, k -> new ArrayList<>()).add(r);
        }
        List<TraceRecord> out = new ArrayList<>();
        for (List<TraceRecord> g : groups.values()) {
            g.sort(Comparator.comparingInt(r -> r.id));
            Map<Integer, List<TraceRecord>> children = new HashMap<>();
            Set<Integer> ids = new HashSet<>();
            for (TraceRecord r : g) {
                ids.add(r.id);
            }
            List<TraceRecord> roots = new ArrayList<>();
            for (TraceRecord r : g) {
                if (r.parentId >= 0 && ids.contains(r.parentId)) {
                    children.computeIfAbsent(r.parentId, k -> new ArrayList<>()).add(r);
                } else {
                    roots.add(r);
                }
            }
            for (TraceRecord r : roots) {
                walk(r, children, out);
            }
        }
        return out;
    }

    private static void walk(@Nonnull TraceRecord r, @Nonnull Map<Integer, List<TraceRecord>> children, @Nonnull List<TraceRecord> out) {
        out.add(r);
        List<TraceRecord> kids = children.get(r.id);
        if (kids != null) {
            for (TraceRecord k : kids) {
                walk(k, children, out);
            }
        }
    }

    /**
     * 整次攻击归哪一类：0 自己打出，1 自己受到，2 与自己无关（在看别的玩家）
     */
    private static int bucket(@Nonnull TraceRecord r, @Nullable UUID self) {
        if (self != null && self.equals(r.rootAttackerId) && !self.equals(r.rootVictimId)) {
            return 0;
        }
        return self != null && self.equals(r.rootVictimId) ? 1 : 2;
    }

    @Nullable
    public static TraceRecord byId(int id) {
        for (TraceRecord r : RECORDS) {
            if (r.id == id) {
                return r;
            }
        }
        return null;
    }

    public static void clear() {
        RECORDS.clear();
    }

    @Nonnull
    public static Component watching() {
        return watching;
    }

    public static int secondsLeft() {
        long passed = (System.currentTimeMillis() - stateReceivedAt) / 1000L;
        return (int) Math.max(0, secondsLeft - passed);
    }

    /**
     * 追踪最后一刻还开着的时间（关掉或到时的那一刻），没开过是 0
     */
    public static long activeUntil() {
        return Math.min(System.currentTimeMillis(), stateReceivedAt + secondsLeft * 1000L);
    }

    public static void state(@Nonnull Component who, int seconds, boolean open) {
        watching = who;
        secondsLeft = seconds;
        stateReceivedAt = System.currentTimeMillis();
        if (open) {
            openScreen(-1);
        }
    }

    public static void receive(@Nonnull TraceRecord record) {
        record.receivedAt = System.currentTimeMillis();
        RECORDS.addFirst(record);
        while (RECORDS.size() > MAX_RECORDS) {
            RECORDS.removeLast();
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof DamageTraceScreen screen) {
            screen.onNewRecord();
        }
    }

    public static void openScreen(int recordId) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new DamageTraceScreen(recordId));
    }

    @Mod.EventBusSubscriber(modid = "battlecorrection", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBusEvents {

        private ModBusEvents() {
        }

        @SubscribeEvent
        public static void onRegisterKeyMappings(@Nonnull RegisterKeyMappingsEvent evt) {
            evt.register(KEY_OPEN);
        }

        @SubscribeEvent
        public static void onRegisterOverlays(@Nonnull RegisterGuiOverlaysEvent evt) {
            evt.registerAboveAll("damage_trace", DamageTraceHud.INSTANCE);
        }
    }

    @Mod.EventBusSubscriber(modid = "battlecorrection", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBusEvents {

        private ForgeBusEvents() {
        }

        @SubscribeEvent
        public static void onClientTick(@Nonnull TickEvent.ClientTickEvent evt) {
            if (evt.phase != TickEvent.Phase.END) {
                return;
            }
            boolean pressed = KEY_OPEN.consumeClick();
            Minecraft mc = Minecraft.getInstance();
            if (pressed && mc.player != null && mc.screen == null) {
                openScreen(-1);
            }
        }

        @SubscribeEvent
        public static void onLoggingOut(@Nonnull ClientPlayerNetworkEvent.LoggingOut evt) {
            clear();
            watching = Component.empty();
            secondsLeft = 0;
        }
    }
}
