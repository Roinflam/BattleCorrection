package pers.roinflam.battlecorrection.fabric.mixin.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.fabric.platform.BattleEntityData;

/**
 * 跟着实体存档走的自定义数据，行为同 NeoForge 的 {@code getPersistentData}：用到时才建，建过就随实体 NBT 存读；
 * 读档时 NBT 里没有这个键就保留现有的。换维度时原版按 NBT 复制实体，数据跟着走；
 * 死亡重生的新玩家对象不读旧玩家的 NBT，数据不跟着走（NeoForge 也是这样）。
 */
@Mixin(Entity.class)
public abstract class FabricEntityPersistentDataMixin implements BattleEntityData {

    @Unique
    private static final String BATTLECORRECTION_DATA_KEY = "BattleCorrectionData";

    @Unique
    private CompoundTag battlecorrection$persistentData;

    @Override
    public CompoundTag battlecorrection$getPersistentData() {
        if (battlecorrection$persistentData == null) {
            battlecorrection$persistentData = new CompoundTag();
        }
        return battlecorrection$persistentData;
    }

    @Inject(method = "saveWithoutId", at = @At("HEAD"))
    private void battlecorrection$savePersistentData(CompoundTag tag, CallbackInfoReturnable<CompoundTag> cir) {
        if (battlecorrection$persistentData != null) {
            tag.put(BATTLECORRECTION_DATA_KEY, battlecorrection$persistentData.copy());
        }
    }

    @Inject(method = "load", at = @At("HEAD"))
    private void battlecorrection$loadPersistentData(CompoundTag tag, CallbackInfo ci) {
        if (tag.contains(BATTLECORRECTION_DATA_KEY, Tag.TAG_COMPOUND)) {
            battlecorrection$persistentData = tag.getCompound(BATTLECORRECTION_DATA_KEY);
        }
    }
}
