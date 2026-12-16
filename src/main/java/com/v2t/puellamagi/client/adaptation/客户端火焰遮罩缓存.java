package com.v2t.puellamagi.client.adaptation;

/** 客户端本地玩家的火焰遮罩状态。 */
public final class 客户端火焰遮罩缓存 {
    private static boolean 隐藏火焰遮罩;

    private 客户端火焰遮罩缓存() {}

    public static boolean 是否隐藏() {
        return 隐藏火焰遮罩;
    }

    public static void 设置隐藏(boolean 隐藏) {
        隐藏火焰遮罩 = 隐藏;
    }

    public static void 清除() {
        隐藏火焰遮罩 = false;
    }
}
