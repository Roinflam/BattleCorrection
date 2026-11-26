package pers.roinflam.battlecorrection.forge.forward;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.bus.Event;
import pers.roinflam.battlecorrection.bus.EventPriority;
import pers.roinflam.battlecorrection.bus.PhasedForwarder;
import pers.roinflam.battlecorrection.forge.forward.client.ForgeClientForwards;

import javax.annotation.Nullable;
import java.util.function.Function;

/**
 * Forge 侧把平台事件转发进本模组总线 {@link BattleBus}。
 * <p>
 * 每种 Forge 事件在 {@link MinecraftForge#EVENT_BUS} 的五档上各挂一个 {@code receiveCanceled = true} 的监听，
 * 每一档只把这一档转给本模组总线（{@link PhasedForwarder}）。包装对象是直通的，读写、取消当场落在 Forge 事件上，
 * 所以本模组监听和别的模组监听之间的先后、改值、取消，和直接挂在 Forge 总线上一样。
 * 五档全挂，不按「现在有没有监听」省，否则以后新监听用了没挂的档位会静默不触发。
 * </p>
 * <p>
 * 在模组构造器里装，和原来 {@code @Mod.EventBusSubscriber} 登记的时机相同，Forge 总线每一档里本模组的位置不变。
 * 加载完成时 {@link BattleBus#verifyProvided()}：谁监听了这里没转发的事件就报错。
 * </p>
 */
public final class ForgeForwarding {

    private static boolean installed;

    private ForgeForwarding() {
    }

    public static synchronized void install(Dist dist, IEventBus modEventBus) {
        if (installed) {
            return;
        }
        installed = true;
        ForgeLogicForwards.install();
        if (dist.isClient()) {
            ForgeClientForwards.install();
        }
        modEventBus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false,
                FMLLoadCompleteEvent.class, e -> BattleBus.verifyProvided());
    }

    /**
     * 转发一种 Forge 事件：五档各挂一个监听，并把 {@code busType} 登记进转发表。
     * Forge 总线把子类事件也分发给父类的监听，所以 {@code platformType} 的子类事件同样经过这里。
     */
    public static <P extends net.minecraftforge.eventbus.api.Event, W extends Event> void forward(
            Class<P> platformType, Class<? extends Event> busType, Class<W> wrapperType, Function<P, W> wrap) {
        Target<P> target = target(busType, wrapperType, wrap);
        // 按名字对：Mohist 一类服务端的总线多一档 MONITOR，按序号取会错位
        for (EventPriority phase : EventPriority.values()) {
            net.minecraftforge.eventbus.api.EventPriority p = net.minecraftforge.eventbus.api.EventPriority.valueOf(phase.name());
            MinecraftForge.EVENT_BUS.addListener(p, true, platformType, e -> target.forwarder.phase(e, phase));
        }
        BattleBus.provide(busType);
    }

    /**
     * 转发 Forge 的 tick 事件：同一个类按 {@code phase} 分成 START / END 两次发，分别对到模组的 Pre / Post。
     * 没有对应模组事件的那一相位传 null。START 和 END 是两个不同的事件对象，各走各的 {@link PhasedForwarder}。
     */
    public static <P extends TickEvent> void forwardTick(Class<P> platformType, @Nullable Target<P> start, @Nullable Target<P> end) {
        for (EventPriority phase : EventPriority.values()) {
            net.minecraftforge.eventbus.api.EventPriority p = net.minecraftforge.eventbus.api.EventPriority.valueOf(phase.name());
            MinecraftForge.EVENT_BUS.addListener(p, true, platformType, e -> {
                Target<P> t = e.phase == TickEvent.Phase.START ? start : end;
                if (t != null) {
                    t.forwarder.phase(e, phase);
                }
            });
        }
        if (start != null) {
            BattleBus.provide(start.busType);
        }
        if (end != null) {
            BattleBus.provide(end.busType);
        }
    }

    public static <P, W extends Event> Target<P> target(Class<? extends Event> busType, Class<W> wrapperType, Function<P, W> wrap) {
        if (!busType.isAssignableFrom(wrapperType)) {
            throw new IllegalArgumentException(wrapperType.getName() + " 不是 " + busType.getName() + " 的子类");
        }
        return new Target<>(busType, new PhasedForwarder<>(BattleBus.get(), wrapperType, wrap));
    }

    /** 一种模组事件的转发目标：登记用的事件类和分档分发器。 */
    public static final class Target<P> {
        final Class<? extends Event> busType;
        final PhasedForwarder<P, ?> forwarder;

        private Target(Class<? extends Event> busType, PhasedForwarder<P, ?> forwarder) {
            this.busType = busType;
            this.forwarder = forwarder;
        }
    }
}
