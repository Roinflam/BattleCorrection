package pers.roinflam.battlecorrection.trace.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import pers.roinflam.battlecorrection.trace.CallerInfo;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.TraceMath;
import pers.roinflam.battlecorrection.trace.TracePhase;
import pers.roinflam.battlecorrection.trace.TraceStep;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * TACZ 子弹。按本服用的 1.1.7 分支写：子弹在 onHitEntity 里算好伤害（距离档位 × 霰弹分摊 → 配件改装 → 命中事件 → 爆头），
 * 部分穿甲时先把护甲在子弹里算掉，再用穿甲伤害源调一次 hurt
 */
public final class TaczTrace {

    private static final String NS = "tacz";
    private static final String BULLET = "com.tacz.guns.entity.EntityKineticBullet";
    private static final String API = "com.tacz.guns.api.TimelessAPI";

    private static final ThreadLocal<Hit> LAST = new ThreadLocal<>();

    private static final class Hit {
        final Entity bullet;
        final Vec3 at;
        final float damage;
        @Nullable
        Object pre;
        float base0;
        boolean head0;
        float mult0;
        final List<Change> changes = new ArrayList<>();

        Hit(Entity bullet, Vec3 at, float damage) {
            this.bullet = bullet;
            this.at = at;
            this.damage = damage;
        }
    }

    private record Change(String what, CallerInfo.Caller caller, float before, float after) {
    }

    private TaczTrace() {
    }

    static void clear() {
        LAST.remove();
    }

    /**
     * EntityKineticBullet.getDamage(Vec3) 的返回：命中点和配件改装后的伤害
     */
    public static void damageAt(@Nonnull Entity bullet, @Nonnull Vec3 at, float value) {
        if (!DamageTracer.active || bullet.level().isClientSide) {
            return;
        }
        LAST.set(new Hit(bullet, at, value));
    }

    /**
     * 命中事件 EntityHurtByGunEvent.Pre 刚构造好：记下原始值，事件对象留着，hurt 时读派发后的最终值
     */
    public static void preCreated(@Nonnull Object ev) {
        Hit h = LAST.get();
        if (h == null || Refl.call(ev, "getBullet") != h.bullet) {
            return;
        }
        h.pre = ev;
        h.base0 = Refl.num(Refl.call(ev, "getBaseAmount"), h.damage);
        h.head0 = Boolean.TRUE.equals(Refl.call(ev, "isHeadShot"));
        h.mult0 = Refl.num(Refl.call(ev, "getHeadshotMultiplier"), 1F);
    }

    public static void preSet(@Nonnull Object ev, @Nonnull String what, float value) {
        Hit h = LAST.get();
        if (h == null || h.pre != ev) {
            return;
        }
        float before = switch (what) {
            case "base" -> Refl.num(Refl.call(ev, "getBaseAmount"), Float.NaN);
            case "mult" -> Refl.num(Refl.call(ev, "getHeadshotMultiplier"), Float.NaN);
            default -> Boolean.TRUE.equals(Refl.call(ev, "isHeadShot")) ? 1F : 0F;
        };
        if (before != value) {
            h.changes.add(new Change(what, CallerInfo.find(), before, value));
        }
    }

    @Nullable
    static DamageTracer.Breakdown describe(@Nonnull DamageSource src, @Nonnull LivingEntity victim, float amount) {
        Hit h = LAST.get();
        if (h == null || h.pre == null) {
            return null;
        }
        Object pre = h.pre;
        Entity hurt = Refl.call(pre, "getHurtEntity") instanceof Entity e ? e : null;
        Entity core = hurt instanceof PartEntity<?> part ? part.getParent() : hurt;
        if (core != victim || (src.getDirectEntity() != h.bullet && (!(h.bullet instanceof net.minecraft.world.entity.projectile.Projectile pr) || src.getDirectEntity() != pr.getOwner()))) {
            return null;
        }
        LAST.remove();
        Entity bullet = h.bullet;
        ResourceLocation gunId = Refl.call(pre, "getGunId") instanceof ResourceLocation r ? r
                : (Refl.get(bullet, "gunId") instanceof ResourceLocation r2 ? r2 : null);
        Component gun = gunName(gunId);
        Component bulletName = ModTraces.tr("gun.bullet", gun);
        List<TraceStep> steps = new ArrayList<>();
        List<Component> idHover = gunId == null ? List.of() : List.of(ModTraces.tr("gun.id", gunId.toString()));

        Object pairs = Refl.get(bullet, "damageAmount");
        float v;
        if (pairs instanceof List<?> list && !list.isEmpty()) {
            float raw0 = Refl.num(Refl.call(list.get(0), "getDamage"), 0F);
            steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.GUN, bulletName, ModTraces.tr("gun.base", TraceMath.fmt(raw0)),
                    0F, raw0, idHover, NS));
            v = raw0;
            Vec3 start = Refl.get(bullet, "startPos") instanceof Vec3 s ? s : null;
            float range = Refl.num(Refl.get(bullet, "distanceAmount"), 0F);
            if (start != null) {
                double dist = h.at.distanceTo(start);
                float first = Refl.num(Refl.call(list.get(0), "getDistance"), 0F);
                float rawB = 0F;
                for (Object pair : list) {
                    float d = Refl.num(Refl.call(pair, "getDistance"), 0F);
                    float eff = first == d ? range : d;
                    if (dist < eff) {
                        rawB = Refl.num(Refl.call(pair, "getDamage"), 0F);
                        break;
                    }
                }
                if (rawB != v) {
                    steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.GUN, ModTraces.tr("gun.distance_who", TraceMath.fmt(dist)),
                            TraceMath.change(v, rawB), v, rawB, List.of(ModTraces.tr("gun.distance_hover", TraceMath.fmt(range))), null));
                    v = rawB;
                }
            }
            float mod = Refl.num(Refl.get(bullet, "damageModifier"), 1F);
            if (mod != 1F && mod > 0F) {
                steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.GUN, ModTraces.tr("gun.pellets_who", Math.round(1F / mod)),
                        TraceMath.times(mod), v, v * mod, List.of(ModTraces.tr("gun.pellets_hover")), null));
                v = Math.max(v * mod, 0F);
            }
            if (!TraceMath.close(v, h.damage)) {
                steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.GUN, ModTraces.tr("gun.attach_who"),
                        TraceMath.change(v, h.damage), v, h.damage, List.of(ModTraces.tr("gun.attach_hover")), NS));
                v = h.damage;
            }
        } else {
            v = h.damage;
            steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.GUN, bulletName, ModTraces.tr("gun.base", TraceMath.fmt(v)),
                    0F, v, idHover, NS));
        }

        if (!TraceMath.close(v, h.base0)) {
            steps.add(ModTraces.row(TraceStep.Kind.UNKNOWN, TracePhase.GUN, Component.translatable("battlecorrection.trace.who.unknown"),
                    TraceMath.change(v, h.base0), v, h.base0, List.of(), null));
            v = h.base0;
        }
        for (Change c : h.changes) {
            Component who = c.caller().object() != null ? c.caller().object() : c.caller().owner().name();
            List<Component> hover = List.of(Component.literal(c.caller().where()), ModTraces.tr("gun.event_hover"));
            switch (c.what()) {
                case "base" -> {
                    steps.add(ModTraces.row(TraceStep.Kind.MOD, TracePhase.GUN, who, TraceMath.change(v, c.after()), v, c.after(), hover, null));
                    v = c.after();
                }
                case "mult" -> steps.add(ModTraces.row(TraceStep.Kind.INFO, TracePhase.GUN, who,
                        ModTraces.tr("gun.mult_changed", TraceMath.fmt(c.before()), TraceMath.fmt(c.after())), v, v, hover, null));
                default -> steps.add(ModTraces.row(TraceStep.Kind.INFO, TracePhase.GUN, who,
                        ModTraces.tr(c.after() > 0F ? "gun.head_forced" : "gun.head_denied"), v, v, hover, null));
            }
        }
        float base = Refl.num(Refl.call(pre, "getBaseAmount"), v);
        if (!TraceMath.close(v, base)) {
            steps.add(ModTraces.row(TraceStep.Kind.UNKNOWN, TracePhase.GUN, ModTraces.tr("gun.event_who"),
                    TraceMath.change(v, base), v, base, List.of(ModTraces.tr("gun.event_hover")), null));
            v = base;
        }
        boolean head = Boolean.TRUE.equals(Refl.call(pre, "isHeadShot"));
        float mult = Math.max(Refl.num(Refl.call(pre, "getHeadshotMultiplier"), 1F), 0F);
        if (head) {
            steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.GUN, ModTraces.tr("gun.headshot_who"), TraceMath.times(mult),
                    v, v * mult, List.of(ModTraces.tr("gun.headshot_hover")), null));
            v *= mult;
        }

        float pierce = Mth.clamp(Refl.num(Refl.get(bullet, "armorIgnore"), 0F), 0F, 1F);
        if (pierce >= 1F) {
            steps.add(ModTraces.row(TraceStep.Kind.INFO, TracePhase.GUN_ARMOR, ModTraces.tr("gun.pierce_who", "100"),
                    ModTraces.tr("gun.pierce_all"), v, v, List.of(), null));
        } else if (pierce > 0F) {
            float armor = victim.getArmorValue();
            float tough = (float) victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            float fin = Math.max(0F, CombatRules.getDamageAfterAbsorb(v * (1F - pierce), armor, tough) + v * pierce);
            steps.add(ModTraces.row(TraceStep.Kind.VANILLA, TracePhase.GUN_ARMOR, ModTraces.tr("gun.pierce_who", TraceMath.fmt(pierce * 100F)),
                    ModTraces.tr("gun.pierce_part", TraceMath.fmt(armor), TraceMath.fmt(tough), TraceMath.fmt((1F - pierce) * 100F)), v, fin,
                    List.of(ModTraces.tr("gun.pierce_hover")), null));
            v = fin;
        }
        return new DamageTracer.Breakdown(ModTraces.source(NS, bulletName), bulletName, v, steps);
    }

    @Nonnull
    private static Component gunName(@Nullable ResourceLocation gunId) {
        if (gunId == null) {
            return ModTraces.tr("gun.unknown");
        }
        if (Refl.callStatic(API, "getCommonGunIndex", gunId) instanceof Optional<?> idx && idx.isPresent()
                && Refl.call(Refl.call(idx.get(), "getPojo"), "getName") instanceof String key && !key.isEmpty()) {
            return Component.translatableWithFallback(key, gunId.getPath());
        }
        return Component.literal(gunId.getPath());
    }
}
