package pers.roinflam.battlecorrection.forge.platform;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import pers.roinflam.battlecorrection.platform.PlatformRegistry;
import pers.roinflam.battlecorrection.platform.Services;
import pers.roinflam.battlecorrection.utils.Reference;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 每个注册表一个 DeferredRegister。入口在构造期先让条目都声明好，再 {@link #attach} 挂到模组总线；
 * 挂上之后再声明直接抛错，免得晚声明的条目静默进不了注册表。
 */
public final class ForgePlatformRegistry implements PlatformRegistry {

    private final Map<ResourceKey<?>, DeferredRegister<?>> registers = new LinkedHashMap<>();
    private boolean attached;

    public static void attach(IEventBus modEventBus) {
        ((ForgePlatformRegistry) Services.registry()).attachAll(modEventBus);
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
}
