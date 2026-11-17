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
import pers.roinflam.battlecorrection.trace.TraceRecord;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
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
