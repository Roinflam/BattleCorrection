package pers.roinflam.battlecorrection.mixin.access;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EnchantmentHelper.class)
public interface EnchantmentHelperInvoker {

    @Invoker("getComponentType")
    static DataComponentType<ItemEnchantments> battlecorrection$getComponentType(ItemStack stack) {
        throw new AssertionError();
    }
}
