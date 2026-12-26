package pers.roinflam.battlecorrection.compat.slots;

import com.google.common.collect.MapMaker;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Collections;
import java.util.Set;
import java.util.function.Consumer;

public final class SlotReapply {

    // 摘下一件会连带移除副本共用的修饰，等这一刻的装备变动都处理完再补。
    private static final Set<LivingEntity> PENDING = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    private SlotReapply() {
    }

    public static void removed(LivingEntity entity, ItemStack stack) {
        if (!stack.isEmpty()) {
            changed(entity);
        }
    }

    public static void changed(LivingEntity entity) {
        if (!entity.level().isClientSide()) {
            PENDING.add(entity);
        }
    }

    public static void flush(Consumer<LivingEntity> apply) {
        for (LivingEntity entity : PENDING) {
            if (PENDING.remove(entity) && entity.isAlive()) {
                apply.accept(entity);
            }
        }
    }
}
