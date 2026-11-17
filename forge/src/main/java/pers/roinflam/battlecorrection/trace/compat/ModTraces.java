package pers.roinflam.battlecorrection.trace.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.ModNames;
import pers.roinflam.battlecorrection.trace.TracePhase;
import pers.roinflam.battlecorrection.trace.TraceSources;
import pers.roinflam.battlecorrection.trace.TraceStep;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * 拔刀剑、枪械（TACZ）、铁魔法这几个自己算伤害的模组：把它们算伤害的各个环节拆成流水最前面几行
 */
public final class ModTraces {

    private ModTraces() {
    }

    /**
     * hurt 开头没人提前报明细时，按伤害来源认一认是不是这几个模组打的
     */
    @Nullable
    public static DamageTracer.Breakdown describe(@Nonnull DamageSource src, @Nonnull LivingEntity victim, float amount) {
        try {
            DamageTracer.Breakdown b = TaczTrace.describe(src, victim, amount);
            if (b == null) {
                b = IronsTrace.describe(src, victim, amount);
            }
            if (b == null) {
                b = SlashBladeTrace.describe(src, victim, amount);
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void tickStart() {
        TaczTrace.clear();
        IronsTrace.clear();
        SlashBladeTrace.areaEnd();
    }

    @Nonnull
    static TraceStep row(@Nonnull TraceStep.Kind kind, @Nonnull TracePhase phase, @Nonnull Component who, @Nonnull Component what,
                         float before, float after, @Nonnull List<Component> hover, @Nullable String ns) {
        TraceStep s = new TraceStep(kind, who, what, before, after, hover).at(phase.title(), Component.empty());
        return ns == null ? s : s.withMod(modName(ns));
    }

    @Nonnull
    static Component modName(@Nonnull String ns) {
        return ModNames.ofId(new ResourceLocation(ns, "x")).name();
    }

    @Nonnull
    static Component source(@Nonnull String ns, @Nonnull Component thing) {
        return TraceSources.withMod(new ResourceLocation(ns, "x"), thing);
    }

    @Nonnull
    static Component tr(@Nonnull String key, Object... args) {
        return Component.translatable("battlecorrection.trace.compat." + key, args);
    }
}
