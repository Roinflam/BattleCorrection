package pers.roinflam.battlecorrection.init;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import pers.roinflam.battlecorrection.effect.BrawlEffect;
import pers.roinflam.battlecorrection.effect.EliminationEffect;
import pers.roinflam.battlecorrection.effect.RiotEffect;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import pers.roinflam.battlecorrection.platform.Services;
import java.util.function.Supplier;

/**
 * 模组药水效果注册类
 */
public class ModMobEffects {

    /**
     * 暴动效果 - 使生物攻击随机目标
     */
    public static final Supplier<MobEffect> RIOT_EFFECT = register(
            "riot_effect",
            () -> new RiotEffect(MobEffectCategory.HARMFUL, 0xFF0000)
    );

    /**
     * 群殴效果 - 使生物攻击随机目标
     */
    public static final Supplier<MobEffect> BRAWL_EFFECT = register(
            "brawl_effect",
            () -> new BrawlEffect(MobEffectCategory.HARMFUL, 0xFF4500)
    );

    /**
     * 消灭效果 - 使生物攻击不同种类的目标
     */
    public static final Supplier<MobEffect> ELIMINATION_EFFECT = register(
            "elimination_effect",
            () -> new EliminationEffect(MobEffectCategory.HARMFUL, 0x8B0000)
    );

    /**
     * 效果实例、增删效果要的是 Holder；注册完之后从注册表取对应的引用
     */
    public static Holder<MobEffect> holder(Supplier<MobEffect> effect) {
        return BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect.get());
    }

    private static Supplier<MobEffect> register(String name, Supplier<MobEffect> factory) {
        return Services.registry().register(Registries.MOB_EFFECT, name, factory);
    }

    public static void init() {
    }
}
