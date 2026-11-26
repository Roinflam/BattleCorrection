package pers.roinflam.battlecorrection.bus;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标在订阅类上：类里的 static {@link SubscribeEvent} 方法由平台入口按 {@code event.Subscribers} 登记表登记到 {@link BattleBus}。
 * 运行期不扫注解；登记表和这个注解一一对应，构建时由 {@code checkSourceRules} 核对。
 * <p>
 * 仅客户端的订阅类（{@code client = true}）只由客户端入口登记：Fabric 专用服上根本不加载这些类，
 * 否则取方法签名时就会碰到服务端没有的客户端类。
 * </p>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface EventBusSubscriber {

    /** 只在客户端登记。监听 {@code client.event} 包下客户端事件的类必须写 true。 */
    boolean client() default false;
}
