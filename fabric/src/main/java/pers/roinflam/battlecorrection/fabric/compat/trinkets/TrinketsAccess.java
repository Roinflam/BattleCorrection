package pers.roinflam.battlecorrection.fabric.compat.trinkets;

import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.world.entity.LivingEntity;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import java.util.Optional;

/**
 * 取实体的 Trinkets 格子。TrinketComponent 继承 Cardinal Components 的接口，CCA 的构件在 Ladysnake 的仓库里拉不下来，
 * 编译期碰不到它的成员，所以 getInventory 用方法句柄调；运行时 CCA 跟着 Trinkets 的 jar 一起装进来。
 */
final class TrinketsAccess {

    private static final MethodHandle GET_INVENTORY;

    static {
        try {
            Class<?> component = Class.forName("dev.emi.trinkets.api.TrinketComponent");
            GET_INVENTORY = MethodHandles.publicLookup().findVirtual(component, "getInventory", MethodType.methodType(Map.class))
                    .asType(MethodType.methodType(Map.class, Object.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Trinkets 的 TrinketComponent.getInventory 不可用", e);
        }
    }

    private TrinketsAccess() {
    }

    /** 组名 → 槽位名 → 格子；实体没有 Trinkets 组件时返回 null */
    @SuppressWarnings("unchecked")
    static Map<String, Map<String, TrinketInventory>> inventories(LivingEntity entity) {
        Optional<?> component = TrinketsApi.getTrinketComponent(entity);
        if (component.isEmpty()) {
            return null;
        }
        try {
            return (Map<String, Map<String, TrinketInventory>>) GET_INVENTORY.invokeExact((Object) component.get());
        } catch (Throwable t) {
            throw new IllegalStateException("读取 Trinkets 格子失败", t);
        }
    }
}
