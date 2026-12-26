package pers.roinflam.battlecorrection.trace;

import net.minecraft.network.chat.Component;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * 流水里一行发生在哪：哪个事件，或者原版的哪个方法。标题是「中文名 + 原名」，详情界面按它分组
 */
public enum TracePhase {
    SOURCE,
    SLASHBLADE,
    GUN,
    SPELL,
    GUN_ARMOR,
    SPELL_RESIST,
    PLAYER_ATTACK,
    MOB_ATTACK,
    CRIT_EVENT,
    HURT,
    ATTACK_EVENT,
    SHIELD_EVENT,
    ACTUALLY_HURT,
    HURT_EVENT,
    ARMOR,
    MAGIC,
    DAMAGE_EVENT,
    SERVER_EVENT;

    @Nonnull
    public Component title() {
        return Component.translatable("battlecorrection.trace.phase." + name().toLowerCase(Locale.ROOT));
    }

    @Nonnull
    public static TracePhase of(@Nonnull MixinSuspects.Spot spot) {
        return switch (spot) {
            case HURT -> HURT;
            case ACTUALLY_HURT, SET_HEALTH -> ACTUALLY_HURT;
            case DEATH -> HURT;
            case HURT_EVENT -> HURT_EVENT;
            case ARMOR_VALUE, ARMOR -> ARMOR;
            case MAGIC -> MAGIC;
            case DAMAGE_EVENT -> DAMAGE_EVENT;
            case ATTACK -> PLAYER_ATTACK;
            case MOB_ATTACK -> MOB_ATTACK;
        };
    }

    @Nullable
    public static TracePhase of(@Nonnull Event ev) {
        if (ev instanceof LivingHurtEvent) {
            return HURT_EVENT;
        }
        if (ev instanceof LivingDamageEvent) {
            return DAMAGE_EVENT;
        }
        if (ev instanceof LivingAttackEvent) {
            return ATTACK_EVENT;
        }
        if (ev instanceof ShieldBlockEvent) {
            return SHIELD_EVENT;
        }
        if (ev instanceof CriticalHitEvent) {
            return CRIT_EVENT;
        }
        return null;
    }
}
