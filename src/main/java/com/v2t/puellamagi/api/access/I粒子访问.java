// 文件路径: src/main/java/com/v2t/puellamagi/api/access/I粒子访问.java

package com.v2t.puellamagi.api.access;

/**
 * 粒子访问接口
 */
public interface I粒子访问 {

    void puellamagi$setTimeStopCreated(boolean value);

    boolean puellamagi$isTimeStopCreated();

    /**
     * 存储当前帧时间（自动从 Minecraft.getTimer().getGameTimeDeltaPartialTick(false) 获取）
     */
    void puellamagi$setPreTSTick();

    float puellamagi$getPreTSTick();

    void puellamagi$resetPreTSTick();
}
