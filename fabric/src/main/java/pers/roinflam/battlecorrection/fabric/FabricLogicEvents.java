package pers.roinflam.battlecorrection.fabric;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.AttackEntityEvent;
import pers.roinflam.battlecorrection.event.CriticalHitEvent;
import pers.roinflam.battlecorrection.event.EntityJoinLevelEvent;
import pers.roinflam.battlecorrection.event.LivingEntityUseItemEvent;
import pers.roinflam.battlecorrection.event.LivingEvent;
import pers.roinflam.battlecorrection.event.LivingHealEvent;
import pers.roinflam.battlecorrection.event.LivingTickEvent;
import pers.roinflam.battlecorrection.event.PlayerEvent;
import pers.roinflam.battlecorrection.event.PlayerTickEvent;
import pers.roinflam.battlecorrection.event.damage.LivingAttackEvent;
import pers.roinflam.battlecorrection.event.damage.LivingDamageEvent;
import pers.roinflam.battlecorrection.event.damage.LivingHurtEvent;
import pers.roinflam.battlecorrection.event.impl.PlayerRespawnEventImpl;

/**
 * 双端都会发的逻辑事件在 Fabric 上的来源。除重生走 Fabric API 回调外，都由 {@code battlecorrection.fabric.mixins.json}
 * 里的 mixin 在 NeoForge 打补丁的同一处直接发到 {@link BattleBus}；Fabric 没有平台总线可以分档穿插，
 * 每个发出点 {@link BattleBus#post} 一次跑完五档。
 * <p>
 * 平台入口在登记订阅类之前调 {@link #init()}，加载完成后再 {@link BattleBus#verifyProvided()}。
 * </p>
 */
public final class FabricLogicEvents {

    private FabricLogicEvents() {
    }

    public static void init() {
        BattleBus.provide(
                LivingAttackEvent.class, LivingHurtEvent.class, LivingDamageEvent.class,
                LivingTickEvent.class, LivingEntityUseItemEvent.Tick.class, LivingEvent.LivingJumpEvent.class,
                LivingHealEvent.class, CriticalHitEvent.class, AttackEntityEvent.class,
                EntityJoinLevelEvent.class, PlayerTickEvent.Post.class,
                PlayerEvent.PlayerLoggedInEvent.class, PlayerEvent.PlayerLoggedOutEvent.class,
                PlayerEvent.PlayerRespawnEvent.class);

        // PlayerList.respawn 末尾，和 NeoForge 同位置；alive 为真即从末地回来（没死）
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                BattleBus.post(new PlayerRespawnEventImpl(newPlayer, alive)));
    }
}
