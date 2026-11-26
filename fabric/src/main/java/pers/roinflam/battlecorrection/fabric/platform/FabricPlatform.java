package pers.roinflam.battlecorrection.fabric.platform;

import com.google.common.collect.Multimap;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import pers.roinflam.battlecorrection.platform.Platform;

import org.jetbrains.annotations.Nullable;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * Fabric 没有对应扩展点的几项按 Forge 扩展方法的默认实现写：别的模组物品在 Forge 上覆写这些方法得到的结果，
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

    /** Forge 的 {@code IForgeItem#getEquipmentSlot} 默认也是 null，调用方按原版规则判。 */
    @Override
    @Nullable
    public EquipmentSlot equipmentSlotOf(ItemStack stack) {
        return null;
    }

    @Override
    public UnaryOperator<Style> rarityStyle(Rarity rarity) {
        return style -> style.withColor(rarity.color);
    }

    /** 只当饰品用的物品由 {@code FabricItemStackModifiersMixin} 清空，收集期间放行，同 Forge。 */
    @Override
    public Multimap<Attribute, AttributeModifier> attributeModifiersOf(ItemStack stack, EquipmentSlot slot) {
        return stack.getAttributeModifiers(slot);
    }
}
