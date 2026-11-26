package pers.roinflam.battlecorrection.forge.forward;

import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import pers.roinflam.battlecorrection.bus.ICancellableEvent;
import pers.roinflam.battlecorrection.bus.WeakEventRef;
import pers.roinflam.battlecorrection.event.AttackEntityEvent;
import pers.roinflam.battlecorrection.event.CriticalHitEvent;
import pers.roinflam.battlecorrection.event.EntityJoinLevelEvent;
import pers.roinflam.battlecorrection.event.ItemTooltipEvent;
import pers.roinflam.battlecorrection.event.LivingEntityUseItemEvent;
import pers.roinflam.battlecorrection.event.LivingEvent;
import pers.roinflam.battlecorrection.event.LivingHealEvent;
import pers.roinflam.battlecorrection.event.LivingTickEvent;
import pers.roinflam.battlecorrection.event.PlayerEvent;
import pers.roinflam.battlecorrection.event.PlayerTickEvent;
import pers.roinflam.battlecorrection.event.damage.LivingAttackEvent;
import pers.roinflam.battlecorrection.event.damage.LivingDamageEvent;
import pers.roinflam.battlecorrection.event.damage.LivingHurtEvent;

import javax.annotation.Nullable;
import java.util.List;

import static pers.roinflam.battlecorrection.forge.forward.ForgeForwarding.forward;
import static pers.roinflam.battlecorrection.forge.forward.ForgeForwarding.forwardTick;
import static pers.roinflam.battlecorrection.forge.forward.ForgeForwarding.target;

/**
 * 双端都有的 Forge 事件的直通包装和转发登记。包装类只弱引用 Forge 事件，所有成员当场读写 Forge 事件，分发结束之后不能再读。
 * <p>
 * 伤害追踪在 Forge 事件的 setAmount / setCanceled 上取调用栈找「谁改的」，所以这里必须当场写，不能攒到最后一次写回；
 * 这几个包装类所在的包在追踪的调用栈里是跳过的。
 * </p>
 */
final class ForgeLogicForwards {

    private ForgeLogicForwards() {
    }

    static void install() {
        forward(net.minecraftforge.event.entity.living.LivingAttackEvent.class, LivingAttackEvent.class, Attack.class, Attack::new);
        forward(net.minecraftforge.event.entity.living.LivingHurtEvent.class, LivingHurtEvent.class, Hurt.class, Hurt::new);
        forward(net.minecraftforge.event.entity.living.LivingDamageEvent.class, LivingDamageEvent.class, Damage.class, Damage::new);
        forward(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent.class, LivingTickEvent.class, LivingTick.class, LivingTick::new);
        forward(net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Tick.class,
                LivingEntityUseItemEvent.Tick.class, UseItemTick.class, UseItemTick::new);
        forward(net.minecraftforge.event.entity.player.CriticalHitEvent.class, CriticalHitEvent.class, CriticalHit.class, CriticalHit::new);
        forward(net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent.class,
                LivingEvent.LivingJumpEvent.class, Jump.class, Jump::new);
        forward(net.minecraftforge.event.entity.living.LivingHealEvent.class, LivingHealEvent.class, Heal.class, Heal::new);
        forward(net.minecraftforge.event.entity.EntityJoinLevelEvent.class, EntityJoinLevelEvent.class, JoinLevel.class, JoinLevel::new);
        // 本模组只用 END 相位
        forwardTick(TickEvent.PlayerTickEvent.class, null,
                target(PlayerTickEvent.Post.class, PlayerTickPost.class, PlayerTickPost::new));
        forward(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class,
                PlayerEvent.PlayerLoggedInEvent.class, LoggedIn.class, LoggedIn::new);
        forward(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.class,
                PlayerEvent.PlayerLoggedOutEvent.class, LoggedOut.class, LoggedOut::new);
        forward(net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.class,
                PlayerEvent.PlayerRespawnEvent.class, Respawn.class, Respawn::new);
        forward(net.minecraftforge.event.entity.player.AttackEntityEvent.class, AttackEntityEvent.class, AttackEntity.class, AttackEntity::new);
        // 提示框事件的类在双端包里，只在客户端发；专用服上挂着不会被调到
        forward(net.minecraftforge.event.entity.player.ItemTooltipEvent.class, ItemTooltipEvent.class, Tooltip.class, Tooltip::new);
    }

    // 伤害三段和生物 tick 在 common 里是带字段的具体类：构造时把 Forge 事件当时的值交给父类，之后的读写全部覆写成落到 Forge 事件上。

    static final class Attack extends LivingAttackEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.living.LivingAttackEvent> e;

        Attack(net.minecraftforge.event.entity.living.LivingAttackEvent e) {
            super(e.getEntity(), e.getSource(), e.getAmount());
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public LivingEntity getEntity() {
            return e.get().getEntity();
        }

        @Override
        public DamageSource getSource() {
            return e.get().getSource();
        }

        @Override
        public float getAmount() {
            return e.get().getAmount();
        }

        @Override
        public boolean isCanceled() {
            return e.get().isCanceled();
        }

        @Override
        public void setCanceled(boolean canceled) {
            e.get().setCanceled(canceled);
        }
    }

    static final class Hurt extends LivingHurtEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.living.LivingHurtEvent> e;

        Hurt(net.minecraftforge.event.entity.living.LivingHurtEvent e) {
            super(e.getEntity(), e.getSource(), e.getAmount());
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public LivingEntity getEntity() {
            return e.get().getEntity();
        }

        @Override
        public DamageSource getSource() {
            return e.get().getSource();
        }

        @Override
        public float getAmount() {
            return e.get().getAmount();
        }

        @Override
        public void setAmount(float amount) {
            e.get().setAmount(amount);
        }

        @Override
        public boolean isCanceled() {
            return e.get().isCanceled();
        }

        @Override
        public void setCanceled(boolean canceled) {
            e.get().setCanceled(canceled);
        }
    }

    static final class Damage extends LivingDamageEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.living.LivingDamageEvent> e;

        Damage(net.minecraftforge.event.entity.living.LivingDamageEvent e) {
            super(e.getEntity(), e.getSource(), e.getAmount());
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public LivingEntity getEntity() {
            return e.get().getEntity();
        }

        @Override
        public DamageSource getSource() {
            return e.get().getSource();
        }

        @Override
        public float getAmount() {
            return e.get().getAmount();
        }

        @Override
        public void setAmount(float amount) {
            e.get().setAmount(amount);
        }

        @Override
        public boolean isCanceled() {
            return e.get().isCanceled();
        }

        @Override
        public void setCanceled(boolean canceled) {
            e.get().setCanceled(canceled);
        }
    }

    static final class LivingTick extends LivingTickEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent> e;

        LivingTick(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent e) {
            super(e.getEntity());
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public LivingEntity getEntity() {
            return e.get().getEntity();
        }

        @Override
        public boolean isCanceled() {
            return e.get().isCanceled();
        }

        @Override
        public void setCanceled(boolean canceled) {
            e.get().setCanceled(canceled);
        }
    }

    static final class UseItemTick extends LivingEntityUseItemEvent.Tick implements ICancellableEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Tick> e;

        UseItemTick(net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Tick e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public LivingEntity getEntity() {
            return e.get().getEntity();
        }

        @Override
        public ItemStack getItem() {
            return e.get().getItem();
        }

        @Override
        public int getDuration() {
            return e.get().getDuration();
        }

        @Override
        public void setDuration(int duration) {
            e.get().setDuration(duration);
        }

        @Override
        public boolean isCanceled() {
            return e.get().isCanceled();
        }

        @Override
        public void setCanceled(boolean canceled) {
            e.get().setCanceled(canceled);
        }
    }

    static final class CriticalHit extends CriticalHitEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.player.CriticalHitEvent> e;

        CriticalHit(net.minecraftforge.event.entity.player.CriticalHitEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Player getEntity() {
            return e.get().getEntity();
        }

        @Override
        public Entity getTarget() {
            return e.get().getTarget();
        }

        @Override
        public boolean isVanillaCritical() {
            return e.get().isVanillaCritical();
        }

        @Override
        public float getDamageMultiplier() {
            return e.get().getDamageModifier();
        }

        @Override
        public void setDamageMultiplier(float multiplier) {
            e.get().setDamageModifier(multiplier);
        }
    }

    static final class Jump extends LivingEvent.LivingJumpEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent> e;

        Jump(net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public LivingEntity getEntity() {
            return e.get().getEntity();
        }
    }

    static final class Heal extends LivingHealEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.living.LivingHealEvent> e;

        Heal(net.minecraftforge.event.entity.living.LivingHealEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public LivingEntity getEntity() {
            return e.get().getEntity();
        }

        @Override
        public float getAmount() {
            return e.get().getAmount();
        }

        @Override
        public void setAmount(float amount) {
            e.get().setAmount(amount);
        }

        @Override
        public boolean isCanceled() {
            return e.get().isCanceled();
        }

        @Override
        public void setCanceled(boolean canceled) {
            e.get().setCanceled(canceled);
        }
    }

    static final class JoinLevel extends EntityJoinLevelEvent implements ICancellableEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.EntityJoinLevelEvent> e;

        JoinLevel(net.minecraftforge.event.entity.EntityJoinLevelEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Entity getEntity() {
            return e.get().getEntity();
        }

        @Override
        public Level getLevel() {
            return e.get().getLevel();
        }

        @Override
        public boolean isCanceled() {
            return e.get().isCanceled();
        }

        @Override
        public void setCanceled(boolean canceled) {
            e.get().setCanceled(canceled);
        }
    }

    static final class PlayerTickPost extends PlayerTickEvent.Post {
        private final WeakEventRef<TickEvent.PlayerTickEvent> e;

        PlayerTickPost(TickEvent.PlayerTickEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Player getEntity() {
            return e.get().player;
        }
    }

    static final class LoggedIn extends PlayerEvent.PlayerLoggedInEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent> e;

        LoggedIn(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Player getEntity() {
            return e.get().getEntity();
        }
    }

    static final class LoggedOut extends PlayerEvent.PlayerLoggedOutEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent> e;

        LoggedOut(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Player getEntity() {
            return e.get().getEntity();
        }
    }

    static final class Respawn extends PlayerEvent.PlayerRespawnEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent> e;

        Respawn(net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Player getEntity() {
            return e.get().getEntity();
        }

        @Override
        public boolean isEndConquered() {
            return e.get().isEndConquered();
        }
    }

    static final class AttackEntity extends AttackEntityEvent implements ICancellableEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.player.AttackEntityEvent> e;

        AttackEntity(net.minecraftforge.event.entity.player.AttackEntityEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Player getEntity() {
            return e.get().getEntity();
        }

        @Override
        public Entity getTarget() {
            return e.get().getTarget();
        }

        @Override
        public boolean isCanceled() {
            return e.get().isCanceled();
        }

        @Override
        public void setCanceled(boolean canceled) {
            e.get().setCanceled(canceled);
        }
    }

    static final class Tooltip extends ItemTooltipEvent {
        private final WeakEventRef<net.minecraftforge.event.entity.player.ItemTooltipEvent> e;

        Tooltip(net.minecraftforge.event.entity.player.ItemTooltipEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public ItemStack getItemStack() {
            return e.get().getItemStack();
        }

        @Override
        @Nullable
        public Player getEntity() {
            return e.get().getEntity();
        }

        @Override
        public List<Component> getToolTip() {
            return e.get().getToolTip();
        }

        @Override
        public TooltipFlag getFlags() {
            return e.get().getFlags();
        }
    }
}
