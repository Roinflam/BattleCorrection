package pers.roinflam.battlecorrection.neoforge.forward;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.common.NeoForge;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.bus.Event;
import pers.roinflam.battlecorrection.bus.EventPriority;
import pers.roinflam.battlecorrection.bus.PhasedForwarder;
import pers.roinflam.battlecorrection.event.LivingTickEvent;
import pers.roinflam.battlecorrection.event.damage.LivingAttackEvent;
import pers.roinflam.battlecorrection.event.damage.LivingDamageEvent;
import pers.roinflam.battlecorrection.event.damage.LivingHurtEvent;
import pers.roinflam.battlecorrection.neoforge.forward.client.NeoClientForwards;

import java.util.function.Function;

/**
 * NeoForge 侧把平台事件转发进本模组总线 {@link BattleBus}。
 * <p>
 * 每种平台事件在 NeoForge 总线的五档上各挂一个 {@code receiveCanceled = true} 的监听，每一档只把这一档转给本模组总线
 * （{@link PhasedForwarder}）。本模组的监听和别的模组的监听之间的先后、改值、取消，和直接挂在 NeoForge 总线上一样。
 * 五档全挂，不按「现在有没有监听」省，否则以后新监听用了没挂的档位会静默不触发。
 * </p>
 * <p>
 * 包装对象是直通的：读写、取消都当场落在平台事件上，不是等监听跑完再一次写回。
 * 平台事件可取消、本模组的事件类没声明取消的，包装类照样实现取消接口，别的模组取消之后本模组后面的普通监听照样跳过。
 * </p>
 * <p>
 * 在模组构造器里装，和原来 {@code @EventBusSubscriber} 登记的时机相同，平台总线每一档里本模组的位置不变。
 * 加载完成时 {@link BattleBus#verifyProvided()}：谁监听了这里没转发、也没人发的事件就报错。
 * </p>
 */
public final class NeoForwarding {

    private static boolean installed;

    private NeoForwarding() {
    }

    public static synchronized void install(Dist dist, IEventBus modEventBus) {
        if (installed) {
            return;
        }
        installed = true;
        NeoLogicForwards.install();
        if (dist.isClient()) {
            NeoClientForwards.install();
        }
        // 伤害三段和生物 tick 由本模块的 mixin 在原版流程里直接发到本模组总线
        BattleBus.provide(LivingAttackEvent.class, LivingHurtEvent.class, LivingDamageEvent.class, LivingTickEvent.class);
        modEventBus.addListener(FMLLoadCompleteEvent.class, e -> BattleBus.verifyProvided());
    }

    /**
     * 转发一种平台事件：五档各挂一个监听，并把 {@code busType} 登记进转发表。
     *
     * @param platformType NeoForge 的事件类（它的子类事件也会经过这里）
     * @param busType      本模组总线上对应的事件类（监听写的就是它）
     * @param wrapperType  直通包装的具体类
     * @param wrap         从平台事件建包装
     */
    public static <P extends net.neoforged.bus.api.Event, W extends Event> void forward(
            Class<P> platformType, Class<? extends Event> busType, Class<W> wrapperType, Function<P, W> wrap) {
        if (!busType.isAssignableFrom(wrapperType)) {
            throw new IllegalArgumentException(wrapperType.getName() + " 不是 " + busType.getName() + " 的子类");
        }
        PhasedForwarder<P, W> forwarder = new PhasedForwarder<>(BattleBus.get(), wrapperType, wrap);
        // 按名字对：Mohist 一类服务端的总线多一档 MONITOR，按序号取会错位
        for (EventPriority phase : EventPriority.values()) {
            net.neoforged.bus.api.EventPriority p = net.neoforged.bus.api.EventPriority.valueOf(phase.name());
            NeoForge.EVENT_BUS.addListener(p, true, platformType, e -> forwarder.phase(e, phase));
        }
        BattleBus.provide(busType);
    }
}
