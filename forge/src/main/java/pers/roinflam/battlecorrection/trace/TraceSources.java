package pers.roinflam.battlecorrection.trace;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Set;

/**
 * 一次伤害「是什么打的」，写成玩家看得懂的说法：近战 · 钻石剑、箭、某模组 · 某投射物、摔落……
 */
public final class TraceSources {

    private TraceSources() {
    }

    @Nonnull
    public static Component describe(@Nonnull DamageSource src, @Nullable Entity attacker, @Nullable Entity direct,
                                     @Nonnull Component weapon) {
        if (direct != null && direct != attacker) {
            return withMod(BuiltInRegistries.ENTITY_TYPE.getKey(direct.getType()), entityName(direct));
        }
        if (attacker instanceof LivingEntity && (src.is(DamageTypes.PLAYER_ATTACK) || src.is(DamageTypes.MOB_ATTACK))) {
            return weapon.getString().isEmpty() ? Component.translatable("battlecorrection.trace.source.unarmed")
                    : Component.translatable("battlecorrection.trace.source.melee", weapon);
        }
        ResourceLocation type = src.typeHolder().unwrapKey().map(k -> k.location()).orElse(null);
        if (type == null) {
            return Component.literal(src.getMsgId());
        }
        return withMod(type, Component.translatableWithFallback("battlecorrection.trace.dtype." + type.getPath(), type.getPath()));
    }

    @Nonnull
    public static Component entityName(@Nonnull Entity e) {
        if (e.hasCustomName() && e.getCustomName() != null) {
            return e.getCustomName().copy();
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (ALIASED.contains(id.toString())) {
            return Component.translatable("battlecorrection.trace.entity." + id.getNamespace() + "." + id.getPath());
        }
        // 有的模组投射物没写语言条目，退回实体 id
        return Component.translatableWithFallback(e.getType().getDescriptionId(), id.getPath());
    }

    // 这些实体原模组没写语言条目，名字由本模组补
    private static final Set<String> ALIASED = Set.of(
            "slashblade:judgement_cut", "slashblade:slash_effect", "slashblade:drive", "slashblade:summoned_sword",
            "slashblade:spiral_swords", "slashblade:storm_swords", "slashblade:blistering_swords", "slashblade:heavy_rain_swords");

    @Nonnull
    public static Component withMod(@Nullable ResourceLocation id, @Nonnull Component thing) {
        ModNames.Owner owner = ModNames.ofId(id);
        if (owner.vanilla()) {
            return thing;
        }
        return Component.translatable("battlecorrection.trace.source.mod", owner.name(), thing);
    }
}
