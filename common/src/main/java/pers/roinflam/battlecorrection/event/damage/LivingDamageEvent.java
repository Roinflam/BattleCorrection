package pers.roinflam.battlecorrection.event.damage;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import pers.roinflam.battlecorrection.bus.ICancellableEvent;
import pers.roinflam.battlecorrection.event.LivingEvent;

/**
 * 伤害链「伤害阶段」：护甲、抗性和伤害吸收都算完之后、扣血之前，可取消、可改数值（取消视为 0）。
 * 伤害为 0 时照样发。
 */
public class LivingDamageEvent extends LivingEvent implements ICancellableEvent {
    private final LivingEntity entity;
    private final DamageSource source;
    private float amount;

    public LivingDamageEvent(LivingEntity entity, DamageSource source, float amount) {
        this.entity = entity;
        this.source = source;
        this.amount = amount;
    }

    @Override
    public LivingEntity getEntity() {
        return entity;
    }

    public DamageSource getSource() {
        return source;
    }

    public float getAmount() {
        return amount;
    }

    public void setAmount(float amount) {
        this.amount = amount;
    }
}
