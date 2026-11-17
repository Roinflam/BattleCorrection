package pers.roinflam.battlecorrection.trace;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * 伤害流水里的一行
 *
 * @param kind   类别，决定颜色
 * @param who    这一步的主语：具体的物品、附魔、效果、属性；只知道是哪个模组时就是模组名
 * @param what   一句话说明做了什么
 * @param mod    主语所属的模组（界面上显示成小标签），原版和主语本身就是模组名时为空
 * @param before 这一步之前的数值
 * @param after  这一步之后的数值
 * @param hover  悬停提示（类名、公式、嫌疑名单）
 * @param phase  发生在哪个事件 / 哪个方法里，界面按它分组
 * @param tag    监听优先级，或 mixin 的注入位置和 priority；取不到为空
 * @param order  执行先后。服务端事后补的行按它插回实际发生的位置，嵌套的一击也按它找到父记录里的那一行
 */
public record TraceStep(@Nonnull Kind kind, @Nonnull Component who, @Nonnull Component what,
                        float before, float after, @Nonnull List<Component> hover,
                        @Nonnull Component phase, @Nonnull Component tag, int order, @Nonnull Component mod) {

    public TraceStep(@Nonnull Kind kind, @Nonnull Component who, @Nonnull Component what,
                     float before, float after, @Nonnull List<Component> hover) {
        this(kind, who, what, before, after, hover, Component.empty(), Component.empty(), 0, Component.empty());
    }

    public TraceStep(@Nonnull Kind kind, @Nonnull Component who, @Nonnull Component what,
                     float before, float after, @Nonnull List<Component> hover,
                     @Nonnull Component phase, @Nonnull Component tag, int order) {
        this(kind, who, what, before, after, hover, phase, tag, order, Component.empty());
    }

    @Nonnull
    public TraceStep withMod(@Nonnull Component mod) {
        return new TraceStep(kind, who, what, before, after, hover, phase, tag, order, mod);
    }

    public enum Kind {
        /**
         * 攻击方算伤害的各项（基础攻击力、修饰符、蓄力、暴击）
         */
        ATTACKER,
        /**
         * 原版规则（护甲、抗性、难度……），已按公式核对
         */
        VANILLA,
        /**
         * 模组 / 插件改的
         */
        MOD,
        /**
         * 不改数值的说明（谁取消了格挡、谁改了暴击倍率）
         */
        INFO,
        /**
         * 有人取消了这次伤害
         */
        CANCEL,
        /**
         * 原版解释不了、也没抓到是谁改的
         */
        UNKNOWN;

        private static final Kind[] VALUES = values();

        @Nonnull
        public static Kind byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : UNKNOWN;
        }
    }

    public float delta() {
        return after - before;
    }

    @Nonnull
    public TraceStep at(@Nonnull Component phase, @Nonnull Component tag) {
        return new TraceStep(kind, who, what, before, after, hover, phase, tag, order, mod);
    }

    @Nonnull
    public TraceStep withOrder(int order) {
        return new TraceStep(kind, who, what, before, after, hover, phase, tag, order, mod);
    }

    @Nonnull
    public TraceStep shifted(float d) {
        return new TraceStep(kind, who, what, before + d, after + d, hover, phase, tag, order, mod);
    }

    public void write(@Nonnull FriendlyByteBuf buf, boolean withHover) {
        buf.writeByte(kind.ordinal());
        buf.writeComponent(who);
        buf.writeComponent(what);
        buf.writeFloat(before);
        buf.writeFloat(after);
        buf.writeComponent(phase);
        buf.writeComponent(tag);
        buf.writeVarInt(order);
        buf.writeComponent(mod);
        List<Component> lines = withHover ? hover : List.of();
        buf.writeVarInt(lines.size());
        for (Component line : lines) {
            buf.writeComponent(line);
        }
    }

    @Nonnull
    public static TraceStep read(@Nonnull FriendlyByteBuf buf) {
        Kind kind = Kind.byId(buf.readByte());
        Component who = buf.readComponent();
        Component what = buf.readComponent();
        float before = buf.readFloat();
        float after = buf.readFloat();
        Component phase = buf.readComponent();
        Component tag = buf.readComponent();
        int order = buf.readVarInt();
        Component mod = buf.readComponent();
        int n = Math.min(buf.readVarInt(), 64);
        List<Component> hover = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            hover.add(buf.readComponent());
        }
        return new TraceStep(kind, who, what, before, after, hover, phase, tag, order, mod);
    }
}
