package pers.roinflam.battlecorrection.init;

import net.minecraft.world.item.Item;
import net.minecraft.core.registries.Registries;
import pers.roinflam.battlecorrection.item.manage.*;
import pers.roinflam.battlecorrection.item.sword.AdvancedSword;
import pers.roinflam.battlecorrection.item.sword.BaseSword;
import pers.roinflam.battlecorrection.item.sword.MasterSword;
import pers.roinflam.battlecorrection.item.sword.ModToolTiers;
import pers.roinflam.battlecorrection.platform.Services;

import java.util.function.Supplier;

/**
 * 模组物品注册类
 * 条目经平台注册器登记（Forge 上是 DeferredRegister）
 */
public class ModItems {

    // 管理权杖

    /**
     * 敌对权杖 - 右键两个生物使它们互相攻击
     */
    public static final Supplier<Item> ENEMY_STAFF = register("enemy_staff",
            () -> new EnemyStaff(new Item.Properties().stacksTo(1)));

    /**
     * 叛军权杖 - 右键一个生物使周围所有生物攻击它
     */
    public static final Supplier<Item> REBEL_STAFF = register("rebel_staff",
            () -> new RebelStaff(new Item.Properties().stacksTo(1)));

    /**
     * 暴动权杖 - 右键一个生物使它攻击附近随机生物
     */
    public static final Supplier<Item> RIOT_STAFF = register("riot_staff",
            () -> new RiotStaff(new Item.Properties().stacksTo(1)));

    /**
     * 群殴权杖 - 右键使附近所有生物互相攻击
     */
    public static final Supplier<Item> BRAWL_STAFF = register("brawl_staff",
            () -> new BrawlStaff(new Item.Properties().stacksTo(1)));

    /**
     * 消灭权杖 - 右键使不同种类生物互相攻击
     */
    public static final Supplier<Item> ELIMINATION_STAFF = register("elimination_staff",
            () -> new EliminationStaff(new Item.Properties().stacksTo(1)));

    // 治疗权杖

    /**
     * 治疗权杖 - 右键生物使其完全恢复生命
     */
    public static final Supplier<Item> HEALING_STAFF = register("healing_staff",
            () -> new HealingStaff(new Item.Properties().stacksTo(1)));

    /**
     * 范围治疗权杖 - 右键生物使周围所有生物完全恢复生命
     */
    public static final Supplier<Item> RANGE_HEALING_STAFF = register("range_healing_staff",
            () -> new RangeHealingStaff(new Item.Properties().stacksTo(1)));

    /**
     * 献祭权杖 - 右键生物使其立即死亡
     */
    public static final Supplier<Item> SACRIFICIAL_STAFF = register("sacrificial_staff",
            () -> new SacrificialStaff(new Item.Properties().stacksTo(1)));

    /**
     * 范围献祭权杖 - 右键生物使周围所有非玩家生物立即死亡
     */
    public static final Supplier<Item> RANGE_SACRIFICIAL_STAFF = register("range_sacrificial_staff",
            () -> new RangeSacrificialStaff(new Item.Properties().stacksTo(1)));

    /**
     * 恢复权杖 - 右键生物清除其所有药水效果
     */
    public static final Supplier<Item> RESTORATION_STAFF = register("restoration_staff",
            () -> new RestorationStaff(new Item.Properties().stacksTo(1)));

    // 剑类武器

    /**
     * 基础之剑
     */
    public static final Supplier<Item> BASE_SWORD = register("base_sword",
            () -> new BaseSword(ModToolTiers.BASE, 3, -2.4F, new Item.Properties()));

    /**
     * 进阶之剑
     */
    public static final Supplier<Item> ADVANCED_SWORD = register("advanced_sword",
            () -> new AdvancedSword(ModToolTiers.ADVANCED, 3, -2.4F, new Item.Properties()));

    /**
     * 大师之剑
     */
    public static final Supplier<Item> MASTER_SWORD = register("master_sword",
            () -> new MasterSword(ModToolTiers.MASTER, 3, -2.4F, new Item.Properties()));

    private static Supplier<Item> register(String name, Supplier<Item> factory) {
        return Services.registry().register(Registries.ITEM, name, factory);
    }

    /** 碰一下这个类，让上面的条目在平台注册器挂上加载器之前都登记好 */
    public static void init() {
    }
}
