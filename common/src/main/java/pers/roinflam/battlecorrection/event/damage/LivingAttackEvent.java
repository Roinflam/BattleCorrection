package pers.roinflam.battlecorrection.event.damage;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import pers.roinflam.battlecorrection.bus.ICancellableEvent;
import pers.roinflam.battlecorrection.event.LivingEvent;

/**
 * 伤害链「攻击阶段」：{@code hurt} 开头、无敌 / 已死 / 抗火检查之前，可取消；{@link #getAmount()} 是原始伤害，只读。
 * Forge 侧由转发层包装 Forge 的同名事件，读写和取消都直接落在 Forge 事件上。
 */
public class LivingAttackEvent extends LivingEvent implements ICancellableEvent {
    private final LivingEntity entity;
    private final DamageSource source;
    private final float amount;

    public LivingAttackEvent(LivingEntity entity, DamageSource source, float amount) {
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
}
