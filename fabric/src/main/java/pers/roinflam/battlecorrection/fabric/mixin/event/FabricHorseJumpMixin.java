package pers.roinflam.battlecorrection.fabric.mixin.event;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.impl.LivingJumpEventImpl;

/**
 * 被骑的马类起跳：{@code AbstractHorse.executeRidersJump} 里 {@code hasImpulse = true} 之后、往前冲那段之前，
 * 和 Forge 1.20.1 的钩子同一句。骆驼重写了这个方法、不调 super，Forge 1.20.1 没给它插钩子，这边也不补。
 * 字段引用的所有者在字节码里写的是 {@code AbstractHorse}（方法里只有这一处写 {@code hasImpulse}）。
 */
@Mixin(AbstractHorse.class)
public abstract class FabricHorseJumpMixin {

    @Inject(method = "executeRidersJump",
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/world/entity/animal/horse/AbstractHorse;hasImpulse:Z",
                    opcode = Opcodes.PUTFIELD,
                    shift = At.Shift.AFTER))
    private void battlecorrection$horseJump(CallbackInfo ci) {
        BattleBus.post(new LivingJumpEventImpl((LivingEntity) (Object) this));
    }
}
