package pers.roinflam.battlecorrection.event.damage;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import pers.roinflam.battlecorrection.bus.ICancellableEvent;
import pers.roinflam.battlecorrection.event.LivingEvent;

/**
 * 伤害链「受伤阶段」：{@code actuallyHurt} 开头、护甲和抗性减免之前，可取消、可改数值。
 * 取消或改到 0 及以下时这一下不扣血；{@code isInvulnerableTo} 为真时不发。
 */
public class LivingHurtEvent extends LivingEvent implements ICancellableEvent {
    private final LivingEntity entity;
    private final DamageSource source;
    private float amount;

    public LivingHurtEvent(LivingEntity entity, DamageSource source, float amount) {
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
