package com.v2t.puellamagi.foundation.magic;

import net.minecraft.world.phys.Vec3;
import java.util.UUID;

/** 只描述能被感知的特征。实际持有者、伤害归属与可仿造的波纹分开。 */
public record 魔力波动(int 波纹, Vec3 位置, double 强度) {
    public 魔力波动 {
        if (!(强度 >= 0 && Double.isFinite(强度) && Double.isFinite(位置.lengthSqr())))
            throw new IllegalArgumentException("无效的魔力波动");
    }

    /** 默认波纹可重复生成，允许不同来源具有相同波纹。 */
    public static int 原生波纹(UUID 来源) { return 来源.hashCode() & 255; }

    /** 距离衰减采用游戏近似。普通墙体不参与光线检测，特殊介质可以另行传入透过率。 */
    public Vec3 接收(Vec3 观察点, double 半径, double 透过率) {
        if (!(半径 > 0 && Double.isFinite(半径) && 透过率 >= 0 && 透过率 <= 1))
            throw new IllegalArgumentException("感知参数越界");
        Vec3 偏移 = 位置.subtract(观察点);
        double 比例平方 = 偏移.lengthSqr() / (半径 * 半径);
        if (比例平方 >= 1 || 强度 == 0 || 透过率 == 0) return Vec3.ZERO;
        return 偏移.normalize().scale(强度 * 透过率 * (1 - 比例平方));
    }
}
