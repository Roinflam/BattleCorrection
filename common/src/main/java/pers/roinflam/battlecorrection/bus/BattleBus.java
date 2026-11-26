package pers.roinflam.battlecorrection.bus;

import java.util.List;
import java.util.function.Consumer;

/**
 * 本模组的事件总线（全局唯一的那一个）。业务代码里原来写 {@code NeoForge.EVENT_BUS.xxx} 的地方改成 {@code BattleBus.xxx}。
 * <p>
 * 怎么用：
 * </p>
 * <ul>
 *     <li>订阅类：类上标 {@link EventBusSubscriber}，方法标 {@link SubscribeEvent}（public static，一个事件参数）；
 *     平台入口按 {@code event.Subscribers} 登记表调 {@link #registerAll(String[])}。</li>
 *     <li>发事件：{@link #post}。Fabric 侧和模组自己发的事件用这个，一次跑完五档。</li>
 *     <li>NeoForge / Forge 的转发层在平台事件的每一档里调 {@link #postPhase}，只跑那一档。</li>
 *     <li>平台转发层启动时 {@link #provide} 声明自己转发 / 发出的事件类，再 {@link #verifyProvided()}；
 *     之后登记的监听如果没有平台在发，当场抛异常。</li>
 *     <li>测试台、运行期临时挂监听用 {@link #on}，返回的句柄 {@code run()} 即摘掉；{@link #dump} / {@link #dumpOrder()} 按执行顺序列出监听。</li>
 * </ul>
 * <p>
 * 实现和语义细节见 {@link BattleEventBus}。
 * </p>
 */
public final class BattleBus {

    private static final BattleEventBus BUS = new BattleEventBus();

    private BattleBus() {
    }

    /** 背后的总线实例，给转发层和测试用。 */
    public static BattleEventBus get() {
        return BUS;
    }

    public static void register(Class<?> type) {
        BUS.register(type);
    }

    /**
     * 按类名逐个登记订阅类。写类名而不是类对象，是为了专用服上不去加载客户端订阅类：
     * 客户端那份只在客户端入口调。
     */
    public static void registerAll(String[] classNames) {
        for (String name : classNames) {
            try {
                BUS.register(Class.forName(name, true, BattleBus.class.getClassLoader()));
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("订阅类登记表里的类不存在：" + name, e);
            }
        }
    }

    public static void register(Object instance) {
        BUS.register(instance);
    }

    public static void unregister(Object target) {
        BUS.unregister(target);
    }

    public static <T extends Event> BattleEventBus.Handle on(Class<T> eventType, EventPriority priority,
                                                             boolean receiveCanceled, Consumer<? super T> handler) {
        return BUS.on(eventType, priority, receiveCanceled, handler);
    }

    public static <T extends Event> T post(T event) {
        return BUS.post(event);
    }

    public static void postPhase(Event event, EventPriority priority) {
        BUS.postPhase(event, priority);
    }

    public static boolean hasListeners(Class<? extends Event> eventClass) {
        return BUS.hasListeners(eventClass);
    }

    public static void provide(Class<?>... eventTypes) {
        BUS.provide(eventTypes);
    }

    public static void verifyProvided() {
        BUS.verifyProvided();
    }

    public static List<String> dump(Class<?> eventClass) {
        return BUS.dump(eventClass);
    }

    public static List<String> dumpOrder() {
        return BUS.dumpOrder();
    }
}
