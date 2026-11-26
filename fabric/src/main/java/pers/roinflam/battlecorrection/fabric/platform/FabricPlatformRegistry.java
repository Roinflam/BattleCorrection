package pers.roinflam.battlecorrection.fabric.platform;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.CreativeModeTab;
import pers.roinflam.battlecorrection.platform.PlatformRegistry;
import pers.roinflam.battlecorrection.utils.Reference;

import java.util.function.Supplier;

/**
 * 当场建对象、当场写进原版注册表，所以声明要在注册表冻结之前做完（物品、效果、创造模式页在主入口里，
 * 属性更早，见 {@code FabricLivingAttributesMixin}）。重名由原版注册表抛异常。
 */
public final class FabricPlatformRegistry implements PlatformRegistry {

    @Override
    @SuppressWarnings("unchecked")
    public <T> Supplier<T> register(ResourceKey<? extends Registry<? super T>> registry, String name, Supplier<T> factory) {
        T value = factory.get();
        Registry.register((Registry<Object>) lookup(registry), id(name), value);
        return () -> value;
    }

    @Override
    public CreativeModeTab.Builder creativeTabBuilder() {
        return FabricItemGroup.builder();
    }

    @Override
    public Holder<Attribute> registerAttribute(String name, Supplier<Attribute> factory) {
        return Registry.registerForHolder(BuiltInRegistries.ATTRIBUTE, id(name), factory.get());
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, name);
    }

    private static Registry<?> lookup(ResourceKey<? extends Registry<?>> key) {
        Registry<?> registry = BuiltInRegistries.REGISTRY.get(key.location());
        if (registry == null) {
            throw new IllegalArgumentException("不是内置注册表：" + key.location());
        }
        return registry;
    }
}
