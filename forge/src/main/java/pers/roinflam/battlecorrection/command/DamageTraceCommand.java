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
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import pers.roinflam.battlecorrection.config.ConfigBattle;
import pers.roinflam.battlecorrection.network.ModNetwork;
import pers.roinflam.battlecorrection.network.packet.DamageTraceStateS2CPacket;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.utils.Reference;

import javax.annotation.Nonnull;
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
 * </pre>
 * 默认所有玩家都能用；服务器配置 damageTraceOpOnly 打开后整组命令只给 OP 2 级。
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class DamageTraceCommand {

    private static final int OP_LEVEL = 2;

    private DamageTraceCommand() {
    }

    public static void register(@Nonnull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("battlecorrection")
                .then(Commands.literal("damage")
                        .requires(s -> !ConfigBattle.DAMAGE_TRACE_OP_ONLY.get() || s.hasPermission(OP_LEVEL))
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
                                                        IntegerArgumentType.getInteger(c, "minutes"))))))));
    }

    private static int maxMinutes() {
        return ConfigBattle.DAMAGE_TRACE_MAX_MINUTES.get();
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
    public static void onServerStopped(@Nonnull ServerStoppedEvent evt) {
        DamageTracer.clearAll();
    }
}
