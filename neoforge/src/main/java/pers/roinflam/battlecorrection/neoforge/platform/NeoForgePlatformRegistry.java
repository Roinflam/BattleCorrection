package pers.roinflam.battlecorrection.neoforge.platform;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import pers.roinflam.battlecorrection.platform.PlatformRegistry;
import pers.roinflam.battlecorrection.platform.Services;
import pers.roinflam.battlecorrection.utils.Reference;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 每个注册表一个 DeferredRegister。入口在构造期先碰一下各 {@code init/Mod*} 类让条目都声明好，
 * 再 {@link #attach} 把它们挂到模组总线；挂上之后不能再声明。
 */
public final class NeoForgePlatformRegistry implements PlatformRegistry {

    private final Map<ResourceKey<?>, DeferredRegister<?>> registers = new LinkedHashMap<>();
    private boolean attached;

    public static void attach(IEventBus modEventBus) {
        ((NeoForgePlatformRegistry) Services.registry()).attachAll(modEventBus);
    }

    private synchronized void attachAll(IEventBus modEventBus) {
        if (attached) {
            throw new IllegalStateException("注册器已经挂到模组总线上了");
        }
        attached = true;
        for (DeferredRegister<?> register : registers.values()) {
            register.register(modEventBus);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public synchronized <T> Supplier<T> register(ResourceKey<? extends Registry<? super T>> registry, String name, Supplier<T> factory) {
        if (attached) {
            throw new IllegalStateException("注册器已经挂上模组总线，不能再声明 " + registry.location() + " / " + name);
        }
        DeferredRegister<Object> register = (DeferredRegister<Object>) registers.computeIfAbsent(registry,
                key -> DeferredRegister.create((ResourceKey<? extends Registry<Object>>) key, Reference.MOD_ID));
        return (Supplier<T>) register.register(name, (Supplier<Object>) factory);
    }

    @Override
    public CreativeModeTab.Builder creativeTabBuilder() {
        return CreativeModeTab.builder();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Holder<Attribute> registerAttribute(String name, Supplier<Attribute> factory) {
        // DeferredRegister 返回的 DeferredHolder 本身就是 Holder
        return (Holder<Attribute>) register(Registries.ATTRIBUTE, name, factory);
    }
}
