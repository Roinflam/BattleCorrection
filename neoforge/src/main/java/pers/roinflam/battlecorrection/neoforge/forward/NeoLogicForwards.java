package pers.roinflam.battlecorrection.neoforge.forward;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import pers.roinflam.battlecorrection.bus.ICancellableEvent;
import pers.roinflam.battlecorrection.bus.WeakEventRef;
import pers.roinflam.battlecorrection.event.AttackEntityEvent;
import pers.roinflam.battlecorrection.event.CriticalHitEvent;
import pers.roinflam.battlecorrection.event.EntityJoinLevelEvent;
import pers.roinflam.battlecorrection.event.ItemTooltipEvent;
import pers.roinflam.battlecorrection.event.LivingEntityUseItemEvent;
import pers.roinflam.battlecorrection.event.LivingEvent;
import pers.roinflam.battlecorrection.event.LivingHealEvent;
import pers.roinflam.battlecorrection.event.PlayerEvent;
import pers.roinflam.battlecorrection.event.PlayerTickEvent;

import javax.annotation.Nullable;
import java.util.List;

import static pers.roinflam.battlecorrection.neoforge.forward.NeoForwarding.forward;

/**
 * 双端都有的平台事件的直通包装和转发登记。包装类只弱引用平台事件，所有成员当场读写平台事件，分发结束之后不能再读。
 */
final class NeoLogicForwards {

    private NeoLogicForwards() {
    }

    static void install() {
        forward(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick.class,
                LivingEntityUseItemEvent.Tick.class, UseItemTick.class, UseItemTick::new);
        forward(net.neoforged.neoforge.event.entity.player.CriticalHitEvent.class, CriticalHitEvent.class, CriticalHit.class, CriticalHit::new);
        forward(net.neoforged.neoforge.event.entity.living.LivingEvent.LivingJumpEvent.class,
                LivingEvent.LivingJumpEvent.class, Jump.class, Jump::new);
        forward(net.neoforged.neoforge.event.entity.living.LivingHealEvent.class, LivingHealEvent.class, Heal.class, Heal::new);
        forward(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, EntityJoinLevelEvent.class, JoinLevel.class, JoinLevel::new);
        forward(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post.class, PlayerTickEvent.Post.class, PlayerTickPost.class, PlayerTickPost::new);
        forward(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class,
                PlayerEvent.PlayerLoggedInEvent.class, LoggedIn.class, LoggedIn::new);
        forward(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.class,
                PlayerEvent.PlayerLoggedOutEvent.class, LoggedOut.class, LoggedOut::new);
        forward(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.class,
                PlayerEvent.PlayerRespawnEvent.class, Respawn.class, Respawn::new);
        forward(net.neoforged.neoforge.event.entity.player.AttackEntityEvent.class, AttackEntityEvent.class, AttackEntity.class, AttackEntity::new);
        // 提示框事件的类在双端包里，只在客户端发；专用服上挂着不会被调到
        forward(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, ItemTooltipEvent.class, Tooltip.class, Tooltip::new);
    }

    static final class UseItemTick extends LivingEntityUseItemEvent.Tick implements ICancellableEvent {
        private final WeakEventRef<net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick> e;

        UseItemTick(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick e) {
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
        private final WeakEventRef<net.neoforged.neoforge.event.entity.player.CriticalHitEvent> e;

        CriticalHit(net.neoforged.neoforge.event.entity.player.CriticalHitEvent e) {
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
            return e.get().getDamageMultiplier();
        }

        @Override
        public void setDamageMultiplier(float multiplier) {
            e.get().setDamageMultiplier(multiplier);
        }
    }

    static final class Jump extends LivingEvent.LivingJumpEvent {
        private final WeakEventRef<net.neoforged.neoforge.event.entity.living.LivingEvent.LivingJumpEvent> e;

        Jump(net.neoforged.neoforge.event.entity.living.LivingEvent.LivingJumpEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public LivingEntity getEntity() {
            return e.get().getEntity();
        }
    }

    static final class Heal extends LivingHealEvent {
        private final WeakEventRef<net.neoforged.neoforge.event.entity.living.LivingHealEvent> e;

        Heal(net.neoforged.neoforge.event.entity.living.LivingHealEvent e) {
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
        private final WeakEventRef<net.neoforged.neoforge.event.entity.EntityJoinLevelEvent> e;

        JoinLevel(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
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
        private final WeakEventRef<net.neoforged.neoforge.event.tick.PlayerTickEvent.Post> e;

        PlayerTickPost(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Player getEntity() {
            return e.get().getEntity();
        }
    }

    static final class LoggedIn extends PlayerEvent.PlayerLoggedInEvent {
        private final WeakEventRef<net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent> e;

        LoggedIn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Player getEntity() {
            return e.get().getEntity();
        }
    }

    static final class LoggedOut extends PlayerEvent.PlayerLoggedOutEvent {
        private final WeakEventRef<net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent> e;

        LoggedOut(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Player getEntity() {
            return e.get().getEntity();
        }
    }

    static final class Respawn extends PlayerEvent.PlayerRespawnEvent {
        private final WeakEventRef<net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent> e;

        Respawn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent e) {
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
        private final WeakEventRef<net.neoforged.neoforge.event.entity.player.AttackEntityEvent> e;

        AttackEntity(net.neoforged.neoforge.event.entity.player.AttackEntityEvent e) {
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
        private final WeakEventRef<net.neoforged.neoforge.event.entity.player.ItemTooltipEvent> e;

        Tooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) {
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
