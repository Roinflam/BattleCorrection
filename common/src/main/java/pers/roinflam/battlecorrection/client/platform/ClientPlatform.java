package pers.roinflam.battlecorrection.client.platform;

import net.minecraft.client.KeyMapping;

/** 客户端专用的平台能力。经 {@link ClientServices#get()} 取，专用服上不能用。 */
public interface ClientPlatform {

    /** 登记按键。要在加载器的按键注册时机之前调（客户端入口里）。 */
    void registerKeyMapping(KeyMapping mapping);
}
