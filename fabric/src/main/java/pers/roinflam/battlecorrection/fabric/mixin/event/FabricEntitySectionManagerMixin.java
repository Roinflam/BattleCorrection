package pers.roinflam.battlecorrection.fabric.mixin.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.impl.EntityJoinLevelEventImpl;

/**
 * 玩家以外的实体加入世界：{@code PersistentEntitySectionManager.addEntity} 第一行，同 NeoForge。
 * 新生成和读区块都经这一处。服务端玩家跳过：{@code ServerLevel.addPlayer} 开头已经发过
 * （{@link FabricServerLevelMixin}），随后又会走到这里。这个管理器只在服务端用，本模组的监听也只管服务端。
 */
@Mixin(PersistentEntitySectionManager.class)
public abstract class FabricEntitySectionManagerMixin<T extends EntityAccess> {

    @Inject(method = "addEntity", at = @At("HEAD"))
    private void battlecorrection$entityJoinLevel(T access, boolean loadedFromDisk, CallbackInfoReturnable<Boolean> cir) {
        if (access instanceof Entity entity && !(entity instanceof ServerPlayer)) {
            BattleBus.post(new EntityJoinLevelEventImpl(entity, entity.level()));
        }
    }
}
