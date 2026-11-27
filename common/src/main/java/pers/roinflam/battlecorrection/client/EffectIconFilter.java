package pers.roinflam.battlecorrection.client;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import pers.roinflam.battlecorrection.effect.BrawlEffect;
import pers.roinflam.battlecorrection.effect.EliminationEffect;
import pers.roinflam.battlecorrection.effect.RiotEffect;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 暴动、群殴、消灭三个效果不在背包效果列表和屏幕右上角显示（没有图标贴图）。
 * 两处绘制都只在开头取一次 getActiveEffects，在这里换成过滤后的集合，效果本身照常生效。
 */
public final class EffectIconFilter {

    private EffectIconFilter() {
    }

    public static boolean isHidden(MobEffect effect) {
        return effect instanceof RiotEffect || effect instanceof BrawlEffect || effect instanceof EliminationEffect;
    }

    public static Collection<MobEffectInstance> visible(Collection<MobEffectInstance> effects) {
        boolean any = false;
        for (MobEffectInstance e : effects) {
            if (isHidden(e.getEffect().value())) {
                any = true;
                break;
            }
        }
        if (!any) {
            return effects;
        }
        List<MobEffectInstance> out = new ArrayList<>(effects.size());
        for (MobEffectInstance e : effects) {
            if (!isHidden(e.getEffect().value())) {
                out.add(e);
            }
        }
        return out;
    }
}
