package pers.roinflam.battlecorrection.compat.slots;

import com.google.common.collect.MapMaker;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.utils.Reference;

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

    public static void restore(LivingEntity entity, Holder<Attribute> attribute, AttributeModifier modifier) {
        if (!Reference.MOD_ID.equals(modifier.id().getNamespace()) || !modifier.id().getPath().startsWith("slot/")) {
            return;
        }
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null && instance.getModifier(modifier.id()) == null) {
            instance.addTransientModifier(modifier);
        }
    }
}
