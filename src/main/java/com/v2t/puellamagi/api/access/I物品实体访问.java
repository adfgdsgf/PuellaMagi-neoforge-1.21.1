// 文件路径: src/main/java/com/v2t/puellamagi/api/access/I物品实体访问.java

package com.v2t.puellamagi.api.access;

/**
 * ItemEntity 访问接口
 *
 * 完全对标 I投射物访问
 */
public interface I物品实体访问 {

    /**
     * 获取速度倍率（惯性衰减用）
     */
    float puellamagi$getSpeedMultiplier();

    /**
     * 设置速度倍率
     */
    void puellamagi$setSpeedMultiplier(float multiplier);

    /**
     * 是否是时停中创建/扔出的掉落物
     */
    boolean puellamagi$isTimeStopCreated();

    /**
     * 设置时停创建标记
     */
    void puellamagi$setTimeStopCreated(boolean created);
}
