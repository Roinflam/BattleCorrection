package pers.roinflam.battlecorrection.trace;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 每个服务器刻里追踪能花的时间：建记录、收尾下发、查来源（走调用栈、反射）都算。一枪打出上千次伤害时
 * 每次都逐条拆、每步都走栈，一刻会拖到几百毫秒。用完以后新的伤害不再逐条记录，已经在记的只记数值。
 * 各世界分组线程共用这一份
 */
final class TraceBudget {

    // 一刻 50 毫秒，追踪只能占零头
    static final long NANOS_PER_TICK = 2_000_000L;

    /**
     * 每刻最多逐条记录多少次伤害（给人看的，不含只给全服统计的）。客户端只留最近 200 条，
     * 一枪几百条全发过去只是白白编码、占带宽
     */
    static final int RECORDS_PER_TICK = 64;
    /**
     * 每刻前几条不看用时，照常查来源。刚开追踪时代码还没编译热，一条就能用掉 2 毫秒，横扫打三个也只记得下第一个
     */
    static final int FREE_RECORDS = 8;
    // 仅在离线验证中关闭预算并同步扫描，避免跳过同一刻的后续样本。
    static final boolean UNLIMITED = Boolean.getBoolean("battlecorrection.trace.noBudget");

    private static final AtomicLong SPENT = new AtomicLong();
    private static final AtomicInteger RECORDS = new AtomicInteger();
    private static volatile int tick = Integer.MIN_VALUE;

    private TraceBudget() {
    }

    static boolean available() {
        return UNLIMITED || !roll() || RECORDS.get() <= FREE_RECORDS || SPENT.get() < NANOS_PER_TICK;
    }

    /**
     * 占一条本刻的记录额度，用完返回 false
     */
    static boolean takeRecord() {
        return UNLIMITED || !roll() || RECORDS.incrementAndGet() <= RECORDS_PER_TICK;
    }

    /**
     * 进了新的一刻就清零；没有服务器时（单测）返回 false，不设限
     */
    private static boolean roll() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return false;
        }
        int now = server.getTickCount();
        if (now != tick) {
            synchronized (TraceBudget.class) {
                if (now != tick) {
                    SPENT.set(0L);
                    RECORDS.set(0);
                    tick = now;
                }
            }
        }
        return true;
    }

    static void charge(long startNanos) {
        SPENT.addAndGet(System.nanoTime() - startNanos);
    }
}
