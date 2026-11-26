package pers.roinflam.battlecorrection.neoforge.platform;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.LoadingModList;
import pers.roinflam.battlecorrection.platform.Platform;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.UnaryOperator;

public final class NeoForgePlatform implements Platform {

    @Override
    public boolean isClient() {
        return FMLEnvironment.dist.isClient();
    }

    @Override
    public boolean isDevelopment() {
        return !FMLEnvironment.production;
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isModLoaded(String modId) {
        ModList list = ModList.get();
        if (list != null) {
            return list.isLoaded(modId);
        }
        // 模组构造期 ModList 可能还没建好，退回加载器的早期清单
        return LoadingModList.get().getModFileById(modId) != null;
    }

    @Override
    public Optional<String> modDisplayName(String modId) {
        return ModList.get().getModContainerById(modId).map(container -> container.getModInfo().getDisplayName());
    }

    @Override
    public CompoundTag persistentData(Entity entity) {
        return entity.getPersistentData();
    }

    @Override
    @Nullable
    public EquipmentSlot equipmentSlotOf(ItemStack stack) {
        return stack.getEquipmentSlot();
    }

    @Override
    public UnaryOperator<Style> rarityStyle(Rarity rarity) {
        return rarity.getStyleModifier();
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return stack.supportsEnchantment(enchantment);
    }

    @Override
    public ItemAttributeModifiers attributeModifiersOf(ItemStack stack) {
        return stack.getAttributeModifiers();
    }
}
