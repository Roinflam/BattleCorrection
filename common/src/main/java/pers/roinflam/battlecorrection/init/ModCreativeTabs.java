package pers.roinflam.battlecorrection.init;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.platform.Services;

import java.util.function.Supplier;

/**
 * 创造模式标签页注册类
 */
public class ModCreativeTabs {

    /**
     * 战斗修正标签页
     */
    public static final Supplier<CreativeModeTab> BATTLE_CORRECTION_TAB = Services.registry().register(
            Registries.CREATIVE_MODE_TAB, "battlecorrection_tab",
            () -> Services.registry().creativeTabBuilder()
                    .icon(() -> new ItemStack(ModItems.ENEMY_STAFF.get()))
                    .title(Component.translatable("itemGroup.battlecorrection_tab"))
                    .displayItems((parameters, output) -> {
                        // 管理权杖
                        output.accept(ModItems.ENEMY_STAFF.get());
                        output.accept(ModItems.REBEL_STAFF.get());
                        output.accept(ModItems.RIOT_STAFF.get());
                        output.accept(ModItems.BRAWL_STAFF.get());
                        output.accept(ModItems.ELIMINATION_STAFF.get());

                        // 治疗权杖
                        output.accept(ModItems.HEALING_STAFF.get());
                        output.accept(ModItems.RANGE_HEALING_STAFF.get());
                        output.accept(ModItems.SACRIFICIAL_STAFF.get());
                        output.accept(ModItems.RANGE_SACRIFICIAL_STAFF.get());
                        output.accept(ModItems.RESTORATION_STAFF.get());

                        // 剑类武器
                        output.accept(ModItems.BASE_SWORD.get());
                        output.accept(ModItems.ADVANCED_SWORD.get());
                        output.accept(ModItems.MASTER_SWORD.get());
                    })
                    .build()
    );

    /** 碰一下这个类，让上面的条目在平台注册器挂上加载器之前都登记好 */
    public static void init() {
    }
}
