package pers.roinflam.battlecorrection.fabric.mixin.event;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.impl.EntityJoinLevelEventImpl;

/**
 * 玩家加入世界：{@code ServerLevel.addPlayer} 第一行，同 NeoForge；登录、重生、切维度都经这里。
 * 不用 Fabric 的 {@code ENTITY_LOAD}：它在加入之后才发。只在服务端发，现有的监听都判了端。
 */
@Mixin(ServerLevel.class)
public abstract class FabricServerLevelMixin {

    @Inject(method = "addPlayer", at = @At("HEAD"))
    private void battlecorrection$playerJoinLevel(ServerPlayer player, CallbackInfo ci) {
        BattleBus.post(new EntityJoinLevelEventImpl(player, (ServerLevel) (Object) this));
    }
}
