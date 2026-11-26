package pers.roinflam.battlecorrection.client.platform;

import pers.roinflam.battlecorrection.platform.Services;

/** 客户端平台实现的查找，和 {@link Services} 分开放，专用服上不会碰到客户端类型。 */
public final class ClientServices {

    private static volatile ClientPlatform client;

    private ClientServices() {
    }

    public static ClientPlatform get() {
        ClientPlatform c = client;
        if (c == null) {
            if (!Services.platform().isClient()) {
                throw new IllegalStateException("专用服上不能取客户端平台实现");
            }
            synchronized (ClientServices.class) {
                c = client;
                if (c == null) {
                    client = c = Services.load(ClientPlatform.class);
                }
            }
        }
        return c;
    }
}
