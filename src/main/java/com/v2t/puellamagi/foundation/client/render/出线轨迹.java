package com.v2t.puellamagi.foundation.client.render;

/** 拾物和主动连线共享出丝、绕紧的节奏。距离取实际路径上的格数。 */
public record 出线轨迹(int 总刻数) {
    private static final float 到达 = .18f;
    public static final float 绕紧 = .37f;
    public static final 帧 完成 = new 帧(1,1);

    public static 出线轨迹 创建(double length) {
        return new 出线轨迹(10 + (int)Math.ceil(6*Math.log1p(length)));
    }

    public record 帧(float 进度, float 缠绕) {}

    public 帧 采样(float age) {
        float t = age / 总刻数;
        if (t >= 绕紧) return 完成;
        return new 帧(缓动(t/到达),缓动((t-到达)/(绕紧-到达)));
    }

    public static float 缓动(float value) {
        float t = Math.clamp(value,0f,1f);
        return t*t*(3-2*t);
    }
}
