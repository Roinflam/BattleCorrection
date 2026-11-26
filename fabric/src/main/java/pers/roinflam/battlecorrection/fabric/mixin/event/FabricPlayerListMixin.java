package pers.roinflam.battlecorrection.fabric.mixin.event;

import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.impl.PlayerLoggedInEventImpl;
import pers.roinflam.battlecorrection.event.impl.PlayerLoggedOutEventImpl;

/**
 * 玩家登录 / 下线，位置同 NeoForge：登录在 {@code placeNewPlayer} 最后（加入世界之后），
 * 下线在 {@code remove} 第一行（存盘、移出世界之前）。1.20.1 的 Fabric API 没有对应回调，两版都用 mixin。
 */
@Mixin(PlayerList.class)
public abstract class FabricPlayerListMixin {

    @Inject(method = "placeNewPlayer", at = @At("TAIL"))
    private void battlecorrection$loggedIn(Connection connection, ServerPlayer player, CommonListenerCookie cookie,
                                           CallbackInfo ci) {
        BattleBus.post(new PlayerLoggedInEventImpl(player));
    }

    @Inject(method = "remove", at = @At("HEAD"))
    private void battlecorrection$loggedOut(ServerPlayer player, CallbackInfo ci) {
        BattleBus.post(new PlayerLoggedOutEventImpl(player));
    }
}
