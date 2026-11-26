package pers.roinflam.battlecorrection.fabric;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import pers.roinflam.battlecorrection.BattleCorrection;
import pers.roinflam.battlecorrection.init.ModAttributes;

import java.util.List;

/**
 * 15 个自定义属性加进生物的默认属性表，对应 NeoForge 入口里的 {@code EntityAttributeModificationEvent}。
 * <p>
 * 原版的默认属性表在模组入口之前就建好了（1.21.1 实测入口前已调 84 次 {@code createLivingAttributes}），
 * 所以由 {@code FabricLivingAttributesMixin} 在第一次建表时触发 {@link ModAttributes} 的类初始化，属性当场注册。
 * </p>
 */
public final class FabricAttributes {

    private static final List<Holder<Attribute>> ALL = List.of(
            ModAttributes.MAGIC_DAMAGE, ModAttributes.ARROW_DAMAGE, ModAttributes.PROJECTILE_DAMAGE,
            ModAttributes.IMMUNE_DAMAGE, ModAttributes.IGNORE_DAMAGE, ModAttributes.REDUCED_FALL_DAMAGE,
            ModAttributes.RESTORE_HEAL, ModAttributes.BLOODTHIRSTY, ModAttributes.ALMIGHTY_BLOODTHIRSTY,
            ModAttributes.BOW_SPEED, ModAttributes.PREPARATION_SPEED, ModAttributes.JUMP_LIFT,
            ModAttributes.VANILLA_CRITICAL_HIT_DAMAGE, ModAttributes.CUSTOM_CRITICAL_CHANCE,
            ModAttributes.CUSTOM_CRITICAL_DAMAGE);

    static {
        BattleCorrection.LOGGER.info("战斗修正 - 自定义属性已在建默认属性表时注册（{} 个）", ALL.size());
    }

    private FabricAttributes() {
    }

    public static List<Holder<Attribute>> all() {
        return ALL;
    }

    public static void addTo(AttributeSupplier.Builder builder) {
        for (Holder<Attribute> attribute : ALL) {
            builder.add(attribute);
        }
    }
}
