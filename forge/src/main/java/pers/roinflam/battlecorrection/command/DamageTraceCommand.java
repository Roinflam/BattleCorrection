package pers.roinflam.battlecorrection.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import pers.roinflam.battlecorrection.trace.TraceConfig;
import pers.roinflam.battlecorrection.network.ModNetwork;
import pers.roinflam.battlecorrection.network.packet.DamageTraceStateS2CPacket;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.stats.DamageStats;
import pers.roinflam.battlecorrection.utils.Reference;

import javax.annotation.Nonnull;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 伤害追踪命令
 * <pre>
 * /battlecorrection damage                       开 / 关自己的追踪
 * /battlecorrection damage on [分钟]              开自己的追踪
 * /battlecorrection damage off                   关掉自己正在看的全部追踪
 * /battlecorrection damage open                  打开流水界面
 * /battlecorrection damage watch &lt;玩家&gt; [分钟]    看别人的伤害
 * /battlecorrection damage stats start [分钟]      全服伤害统计（3 级权限），到时写报告
 * /battlecorrection damage stats stop|status
 * </pre>
 * 默认所有玩家都能用；服务器配置 damageTraceOpOnly 打开后整组命令只给 OP 2 级。
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class DamageTraceCommand {

    private static final int OP_LEVEL = 2;
    private static final int STATS_LEVEL = 3;
    private static final int STATS_DEFAULT_MINUTES = 60;

    private DamageTraceCommand() {
    }

    public static void register(@Nonnull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("battlecorrection")
                .then(Commands.literal("damage")
                        .requires(s -> !TraceConfig.OP_ONLY.get() || s.hasPermission(OP_LEVEL))
                        .executes(c -> toggle(c.getSource()))
                        .then(Commands.literal("on")
                                .executes(c -> on(c.getSource(), maxMinutes()))
                                .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 120))
                                        .executes(c -> on(c.getSource(), IntegerArgumentType.getInteger(c, "minutes")))))
                        .then(Commands.literal("off")
                                .executes(c -> off(c.getSource())))
                        .then(Commands.literal("open")
                                .executes(c -> open(c.getSource())))
                        .then(Commands.literal("watch")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(c -> watch(c.getSource(), EntityArgument.getPlayer(c, "player"), maxMinutes()))
                                        .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 120))
                                                .executes(c -> watch(c.getSource(), EntityArgument.getPlayer(c, "player"),
                                                        IntegerArgumentType.getInteger(c, "minutes"))))))
                        .then(Commands.literal("stats")
                                .requires(s -> s.hasPermission(STATS_LEVEL))
                                .then(Commands.literal("start")
                                        .executes(c -> statsStart(c.getSource(), STATS_DEFAULT_MINUTES))
                                        .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 1440))
                                                .executes(c -> statsStart(c.getSource(), IntegerArgumentType.getInteger(c, "minutes")))))
                                .then(Commands.literal("stop")
                                        .executes(c -> statsStop(c.getSource())))
                                .then(Commands.literal("status")
                                        .executes(c -> statsStatus(c.getSource()))))));
    }

    private static int maxMinutes() {
        return TraceConfig.MAX_MINUTES.get();
    }

    private static int toggle(@Nonnull CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer self = source.getPlayerOrException();
        if (DamageTracer.watchedBy(self.getUUID()).containsKey(self.getUUID())) {
            return off(source);
        }
        return on(source, maxMinutes());
    }

    private static int on(@Nonnull CommandSourceStack source, int minutes) throws CommandSyntaxException {
        ServerPlayer self = source.getPlayerOrException();
        int m = Math.min(minutes, maxMinutes());
        DamageTracer.watch(self.getUUID(), self.getUUID(), now(source.getServer()) + m * 1200L);
        source.sendSuccess(() -> Component.translatable("command.battlecorrection.damage.on", m), false);
        sendState(self, false);
        return 1;
    }

    private static int off(@Nonnull CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer self = source.getPlayerOrException();
        for (UUID subject : DamageTracer.watchedBy(self.getUUID()).keySet()) {
            DamageTracer.unwatch(subject, self.getUUID());
        }
        source.sendSuccess(() -> Component.translatable("command.battlecorrection.damage.off"), false);
        sendState(self, false);
        return 1;
    }

    private static int open(@Nonnull CommandSourceStack source) throws CommandSyntaxException {
        sendState(source.getPlayerOrException(), true);
        return 1;
    }

    private static int watch(@Nonnull CommandSourceStack source, @Nonnull ServerPlayer target, int minutes)
            throws CommandSyntaxException {
        ServerPlayer self = source.getPlayerOrException();
        int m = Math.min(minutes, maxMinutes());
        DamageTracer.watch(target.getUUID(), self.getUUID(), now(source.getServer()) + m * 1200L);
        source.sendSuccess(() -> Component.translatable("command.battlecorrection.damage.watch", target.getDisplayName(), m), false);
        sendState(self, false);
        return 1;
    }

    private static int statsStart(@Nonnull CommandSourceStack source, int minutes) {
        int m = Math.min(minutes, TraceConfig.STATS_MAX_MINUTES.get());
        ServerPlayer self = source.getPlayer();
        if (!DamageStats.start(source.getServer(), m, self != null ? self.getUUID() : null)) {
            DamageStats.Status st = DamageStats.status(source.getServer());
            source.sendFailure(DamageStats.message("command.battlecorrection.damage.stats.already",
                    st != null ? st.remainingSeconds() / 60 : 0));
            return 0;
        }
        source.sendSuccess(() -> DamageStats.message("command.battlecorrection.damage.stats.started", m), true);
        return 1;
    }

    private static int statsStop(@Nonnull CommandSourceStack source) {
        if (DamageStats.cancelPreparation()) {
            source.sendSuccess(() -> DamageStats.message("command.battlecorrection.damage.stats.cancelled"), true);
            return 1;
        }
        Path p = DamageStats.stop("command", false);
        if (p == null) {
            source.sendFailure(DamageStats.message("command.battlecorrection.damage.stats.not_running"));
            return 0;
        }
        source.sendSuccess(() -> DamageStats.message("command.battlecorrection.damage.stats.stopped", reportPath(p)), true);
        return 1;
    }

    private static int statsStatus(@Nonnull CommandSourceStack source) {
        DamageStats.Status st = DamageStats.status(source.getServer());
        if (st == null) {
            source.sendFailure(DamageStats.message("command.battlecorrection.damage.stats.not_running"));
            return 0;
        }
        if (!st.started()) {
            source.sendSuccess(() -> DamageStats.message("command.battlecorrection.damage.stats.preparing"), false);
            return 1;
        }
        source.sendSuccess(() -> DamageStats.message("command.battlecorrection.damage.stats.status",
                st.elapsedSeconds() / 60, st.remainingSeconds() / 60, st.records(), st.lite(), st.entries(), st.maxEntries()), false);
        return 1;
    }

    @Nonnull
    private static String reportPath(@Nonnull Path json) {
        String name = json.getFileName().toString();
        return name.endsWith(".json") ? name.substring(0, name.length() - 5) : name;
    }

    private static long now(@Nonnull MinecraftServer server) {
        return server.getTickCount();
    }

    public static void sendState(@Nonnull ServerPlayer viewer, boolean open) {
        MinecraftServer server = viewer.getServer();
        if (server == null) {
            return;
        }
        Map<UUID, Long> watched = DamageTracer.watchedBy(viewer.getUUID());
        MutableComponent names = Component.empty();
        long last = 0;
        boolean first = true;
        for (Map.Entry<UUID, Long> e : watched.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) {
                continue;
            }
            if (!first) {
                names.append(", ");
            }
            names.append(p.getDisplayName());
            first = false;
            last = Math.max(last, e.getValue());
        }
        int seconds = (int) Math.max(0, (last - now(server)) / 20);
        ModNetwork.sendToPlayer(viewer, new DamageTraceStateS2CPacket(names, seconds, open));
    }

    @SubscribeEvent
    public static void onServerTick(@Nonnull TickEvent.ServerTickEvent evt) {
        if (evt.phase == TickEvent.Phase.END) {
            DamageStats.Finished done = DamageStats.tick(evt.getServer());
            if (done != null) {
                Component msg = DamageStats.message("command.battlecorrection.damage.stats.finished", reportPath(done.report()));
                evt.getServer().sendSystemMessage(msg);
                ServerPlayer starter = done.starter() != null ? evt.getServer().getPlayerList().getPlayer(done.starter()) : null;
                if (starter != null) {
                    starter.sendSystemMessage(msg);
                }
            }
        }
        if (!DamageTracer.active) {
            return;
        }
        if (evt.phase == TickEvent.Phase.START) {
            DamageTracer.tickStart();
            return;
        }
        MinecraftServer server = evt.getServer();
        if (server == null || server.getTickCount() % 20 != 0) {
            return;
        }
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            online.add(p.getUUID());
        }
        for (Map.Entry<UUID, Integer> e : DamageTracer.takeOmitted().entrySet()) {
            ServerPlayer viewer = server.getPlayerList().getPlayer(e.getKey());
            if (viewer != null) {
                viewer.sendSystemMessage(Component.translatableWithFallback("command.battlecorrection.damage.omitted",
                        "伤害追踪：过去一秒内另有 %s 次伤害因同一刻内伤害过多，未逐条记录。", e.getValue()));
            }
        }
        List<UUID[]> expired = DamageTracer.expire(now(server), online);
        Set<UUID> notified = new HashSet<>();
        for (UUID[] pair : expired) {
            ServerPlayer viewer = server.getPlayerList().getPlayer(pair[1]);
            if (viewer != null && notified.add(viewer.getUUID())) {
                viewer.sendSystemMessage(Component.translatable("command.battlecorrection.damage.expired"));
                sendState(viewer, false);
            }
        }
    }

    @SubscribeEvent
    public static void onLevelTickDamageTrace(@Nonnull TickEvent.LevelTickEvent evt) {
        if (evt.phase != TickEvent.Phase.START || !DamageTracer.active || evt.level.isClientSide()) {
            return;
        }
        MinecraftServer server = evt.level.getServer();
        if (server != null) {
            DamageTracer.levelTickStart(server.getTickCount());
        }
    }

    @SubscribeEvent
    public static void onServerStopping(@Nonnull ServerStoppingEvent evt) {
        DamageStats.stop("server_stop", true);
    }

    @SubscribeEvent
    public static void onServerStopped(@Nonnull ServerStoppedEvent evt) {
        DamageTracer.clearAll();
    }
}
