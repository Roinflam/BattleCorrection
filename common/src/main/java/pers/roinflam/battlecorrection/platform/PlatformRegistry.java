package pers.roinflam.battlecorrection.platform;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;

import java.util.function.Supplier;

/**
 * 注册表条目的登记。Forge 上每个注册表一个 DeferredRegister，入口构造期挂到模组总线；
 * Fabric 上立即注册。注册名不带命名空间，一律是本模组的。
 */
public interface PlatformRegistry {

    <T> Supplier<T> register(ResourceKey<? extends Registry<? super T>> registry, String name, Supplier<T> factory);

    CreativeModeTab.Builder creativeTabBuilder();
}
