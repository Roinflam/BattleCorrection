package pers.roinflam.battlecorrection.trace;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 一次 hurt 调用的完整流水，服务端拼好整条发给客户端
 */
public final class TraceRecord {

    /**
     * 单条记录下发的体积上限；超了先丢悬停提示，再截掉多余的行
     */
    public static final int MAX_BYTES = 48 * 1024;
    public static final int MAX_STEPS = 80;

    public enum Outcome {
        /**
         * 正常扣血
         */
        APPLIED,
        /**
         * 被取消 / 被盾牌全挡 / 被忽略，没扣血
         */
        NO_DAMAGE,
        /**
         * 追踪中途断了（被别的模组提前返回），数据不完整
         */
        INCOMPLETE;

        private static final Outcome[] VALUES = values();

        @Nonnull
        public static Outcome byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : INCOMPLETE;
        }
    }

    public int id;
    public int parentId = -1;
    /**
     * 嵌套的一击：父记录里标出「这里另起一次伤害」那一行的 order，没有为 -1
     */
    public int parentOrder = -1;
    /**
     * 同一次攻击（一条根记录、它引出的连锁伤害，以及同一发起者相邻几刻内的其他根记录）共用一个编号
     */
    public int attackId;
    /**
     * 连锁层数，根记录为 0
     */
    public int depth;
    /**
     * 这次攻击第一条根记录的攻击者和目标，客户端据此把整次攻击归到「打出」或「受到」
     */
    @Nullable
    public UUID rootAttackerId;
    @Nonnull
    public UUID rootVictimId = new UUID(0, 0);
    public long gameTime;
    @Nullable
    public UUID attackerId;
    @Nonnull
    public UUID victimId = new UUID(0, 0);
    @Nonnull
    public Component attacker = Component.empty();
    @Nonnull
    public Component direct = Component.empty();
    @Nonnull
    public Component victim = Component.empty();
    @Nonnull
    public String damageType = "";
    @Nonnull
    public Component initiator = Component.empty();
    @Nonnull
    public List<Component> initiatorHover = new ArrayList<>();
    @Nonnull
    public Component weapon = Component.empty();
    /**
     * 这一击是什么打的（近战 · 钻石剑、某模组 · 某技能），给玩家看的说法
     */
    @Nonnull
    public Component source = Component.empty();
    public float entry;
    public float finalValue;
    public float healthLoss;
    public float absorbed;
    public float victimHealthAfter;
    public float victimMaxHealth;
    @Nonnull
    public Outcome outcome = Outcome.INCOMPLETE;
    @Nonnull
    public Component outcomeText = Component.empty();
    public boolean reconciled;
    public float mismatch;
    /**
     * 目标是训练假人：不真掉血，healthLoss 记的是它头上显示的伤害
     */
    public boolean dummy;
    /**
     * 客户端收到的时刻（毫秒），不进网络包
     */
    public long receivedAt;
    @Nonnull
    public final List<TraceStep> steps = new ArrayList<>();

    // 下面几项只给全服统计用，不进网络包

    /**
     * 超出每秒逐步拆解上限的伤害只记数值，steps 里只有取消那一行
     */
    public boolean lite;
    /**
     * 受击前的生命值加金色心
     */
    public float healthBefore;
    /**
     * 进入扣血时的生命值加金色心，这一下伤害到这个数就是致命的；没走到扣血为 NaN
     */
    public float lethalLine = Float.NaN;
    /**
     * 致命的一下之后目标还活着：谁救的
     */
    @Nullable
    public Save save;

    /**
     */
    public record Save(@Nonnull String kind, @Nonnull Component who, @Nonnull String where, float damage) {
    }

    public void write(@Nonnull FriendlyByteBuf out) {
        FriendlyByteBuf tmp = new FriendlyByteBuf(Unpooled.buffer());
        try {
            writeRaw(tmp, true, MAX_STEPS);
            if (tmp.readableBytes() > MAX_BYTES) {
                tmp.clear();
                writeRaw(tmp, false, MAX_STEPS);
            }
            int keep = MAX_STEPS;
            while (tmp.readableBytes() > MAX_BYTES && keep > 8) {
                keep /= 2;
                tmp.clear();
                writeRaw(tmp, false, keep);
            }
            out.writeBytes(tmp);
        } finally {
            tmp.release();
        }
    }

    private void writeRaw(@Nonnull FriendlyByteBuf buf, boolean hover, int maxSteps) {
        buf.writeVarInt(id);
        buf.writeVarInt(parentId);
        buf.writeVarInt(parentOrder);
        buf.writeVarInt(attackId);
        buf.writeVarInt(depth);
        buf.writeBoolean(rootAttackerId != null);
        if (rootAttackerId != null) {
            buf.writeUUID(rootAttackerId);
        }
        buf.writeUUID(rootVictimId);
        buf.writeLong(gameTime);
        buf.writeBoolean(attackerId != null);
        if (attackerId != null) {
            buf.writeUUID(attackerId);
        }
        buf.writeUUID(victimId);
        buf.writeComponent(attacker);
        buf.writeComponent(direct);
        buf.writeComponent(victim);
        buf.writeUtf(damageType, 256);
        buf.writeComponent(initiator);
        List<Component> ih = hover ? initiatorHover : List.of();
        buf.writeVarInt(ih.size());
        for (Component c : ih) {
            buf.writeComponent(c);
        }
        buf.writeComponent(weapon);
        buf.writeComponent(source);
        buf.writeFloat(entry);
        buf.writeFloat(finalValue);
        buf.writeFloat(healthLoss);
        buf.writeFloat(absorbed);
        buf.writeFloat(victimHealthAfter);
        buf.writeFloat(victimMaxHealth);
        buf.writeByte(outcome.ordinal());
        buf.writeComponent(outcomeText);
        buf.writeBoolean(reconciled);
        buf.writeFloat(mismatch);
        buf.writeBoolean(dummy);
        int n = Math.min(steps.size(), maxSteps);
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            steps.get(i).write(buf, hover);
        }
    }

    @Nonnull
    public static TraceRecord read(@Nonnull FriendlyByteBuf buf) {
        TraceRecord r = new TraceRecord();
        r.id = buf.readVarInt();
        r.parentId = buf.readVarInt();
        r.parentOrder = buf.readVarInt();
        r.attackId = buf.readVarInt();
        r.depth = buf.readVarInt();
        if (buf.readBoolean()) {
            r.rootAttackerId = buf.readUUID();
        }
        r.rootVictimId = buf.readUUID();
        r.gameTime = buf.readLong();
        if (buf.readBoolean()) {
            r.attackerId = buf.readUUID();
        }
        r.victimId = buf.readUUID();
        r.attacker = buf.readComponent();
        r.direct = buf.readComponent();
        r.victim = buf.readComponent();
        r.damageType = buf.readUtf(256);
        r.initiator = buf.readComponent();
        int ih = Math.min(buf.readVarInt(), 64);
        for (int i = 0; i < ih; i++) {
            r.initiatorHover.add(buf.readComponent());
        }
        r.weapon = buf.readComponent();
        r.source = buf.readComponent();
        r.entry = buf.readFloat();
        r.finalValue = buf.readFloat();
        r.healthLoss = buf.readFloat();
        r.absorbed = buf.readFloat();
        r.victimHealthAfter = buf.readFloat();
        r.victimMaxHealth = buf.readFloat();
        r.outcome = Outcome.byId(buf.readByte());
        r.outcomeText = buf.readComponent();
        r.reconciled = buf.readBoolean();
        r.mismatch = buf.readFloat();
        r.dummy = buf.readBoolean();
        int n = Math.min(buf.readVarInt(), MAX_STEPS);
        for (int i = 0; i < n; i++) {
            r.steps.add(TraceStep.read(buf));
        }
        return r;
    }
}
