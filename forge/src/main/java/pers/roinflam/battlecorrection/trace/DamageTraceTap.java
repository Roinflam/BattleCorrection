package pers.roinflam.battlecorrection.trace;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/** {@link TraceTap} 的 Forge 实现，原样转给 {@link DamageTracer}。 */
public final class DamageTraceTap implements TraceTap.Tap {

    @Override
    public boolean active() {
        return DamageTracer.active;
    }

    @Override
    public void note(LivingEntity victim, Component who, float factor, List<Component> hover) {
        DamageTracer.note(victim, who, factor, hover);
    }

    @Override
    public void noteSet(LivingEntity victim, Component who, Component what, float value, List<Component> hover) {
        DamageTracer.noteSet(victim, who, what, value, hover);
    }

    @Override
    public void noteConfig(LivingEntity victim, String key, float multiplier) {
        DamageTracer.noteConfig(victim, key, multiplier);
    }

    @Override
    public void dropNotes(LivingEntity victim) {
        DamageTracer.dropNotes(victim);
    }

    @Override
    public String fmt(double value) {
        return TraceMath.fmt(value);
    }
}
