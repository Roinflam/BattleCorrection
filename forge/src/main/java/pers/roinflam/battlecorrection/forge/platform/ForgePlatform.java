package pers.roinflam.battlecorrection.forge.platform;

import com.google.common.collect.Multimap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import pers.roinflam.battlecorrection.platform.Platform;
import pers.roinflam.battlecorrection.trace.TraceConfig;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.UnaryOperator;

public final class ForgePlatform implements Platform {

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
        return FMLLoader.getLoadingModList().getModFileById(modId) != null;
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
    public Multimap<Attribute, AttributeModifier> attributeModifiersOf(ItemStack stack, EquipmentSlot slot) {
        return stack.getAttributeModifiers(slot);
    }

    @Override
    public void extraBattleConfig(Object builder) {
        TraceConfig.define((ForgeConfigSpec.Builder) builder);
    }
}
