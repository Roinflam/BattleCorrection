package pers.roinflam.battlecorrection.trace;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 伤害追踪的门面。追踪只在 1.20.1 Forge 版里有，Forge 入口装上真正的实现；
 * 别的平台一直是空实现，监听里的报数调用什么都不做。
 * <p>
 * 调用方照旧先判 {@link Tap#active()} 再拼说明文字，关着的时候不多花一分开销。
 * 这里不能有和 Forge 模块追踪包里同名的类：打包时 common 并进 Forge 的 jar，同包同名只会留一份。
 * </p>
 */
public final class TraceTap {

    public interface Tap {

        boolean active();

        /** 本模组的监听在 setAmount 之前报：这一下是哪条配置 / 哪个属性、乘了多少。 */
        void note(LivingEntity victim, Component who, float factor, List<Component> hover);

        /** 同上，但不是乘法，直接改成 value（下限、上限这类）。 */
        void noteSet(LivingEntity victim, Component who, Component what, float value, List<Component> hover);

        /** 本模组配置文件里的某个倍率。 */
        void noteConfig(LivingEntity victim, String key, float multiplier);

        /** 报了说明但最后没改数，丢掉。 */
        void dropNotes(LivingEntity victim);

        /** 说明文字里的数值格式，和追踪界面里其他数字一致。 */
        String fmt(double value);
    }

    private static final Tap NONE = new Tap() {
        @Override
        public boolean active() {
            return false;
        }

        @Override
        public void note(LivingEntity victim, Component who, float factor, List<Component> hover) {
        }

        @Override
        public void noteSet(LivingEntity victim, Component who, Component what, float value, List<Component> hover) {
        }

        @Override
        public void noteConfig(LivingEntity victim, String key, float multiplier) {
        }

        @Override
        public void dropNotes(LivingEntity victim) {
        }

        @Override
        public String fmt(double value) {
            return String.format(Locale.ROOT, "%.2f", value);
        }
    };

    private static volatile Tap tap = NONE;

    private TraceTap() {
    }

    public static Tap get() {
        return tap;
    }

    public static void install(Tap impl) {
        tap = Objects.requireNonNull(impl, "impl");
    }
}
