package pers.roinflam.battlecorrection.fabric.platform;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import pers.roinflam.battlecorrection.platform.Platform;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * Fabric 没有对应扩展点的几项按 NeoForge 扩展方法的默认实现写：别的模组物品在 NeoForge 上覆写这些方法得到的结果，
 * 在 Fabric 上体现不出来。
 */
public final class FabricPlatform implements Platform {

    @Override
    public boolean isClient() {
        return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
    }

    @Override
    public boolean isDevelopment() {
        return FabricLoader.getInstance().isDevelopmentEnvironment();
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public Optional<String> modDisplayName(String modId) {
        return FabricLoader.getInstance().getModContainer(modId).map(container -> container.getMetadata().getName());
    }

    @Override
    public CompoundTag persistentData(Entity entity) {
        return ((BattleEntityData) entity).battlecorrection$getPersistentData();
    }

    @Override
    @Nullable
    public EquipmentSlot equipmentSlotOf(ItemStack stack) {
        return null;
    }

    @Override
    public UnaryOperator<Style> rarityStyle(Rarity rarity) {
        return style -> style.withColor(rarity.color());
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return stack.is(Items.ENCHANTED_BOOK) || enchantment.value().isSupportedItem(stack);
    }

    /**
     * 同 NeoForge 去掉事件那一步之后的结果：物品自己的组件，组件为空时退回物品类声明的默认属性。
     * 附魔给的属性不在里面（NeoForge 也不含）。
     */
    @Override
    public ItemAttributeModifiers attributeModifiersOf(ItemStack stack) {
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        if (modifiers.modifiers().isEmpty()) {
            return stack.getItem().getDefaultAttributeModifiers();
        }
        return modifiers;
    }
}
