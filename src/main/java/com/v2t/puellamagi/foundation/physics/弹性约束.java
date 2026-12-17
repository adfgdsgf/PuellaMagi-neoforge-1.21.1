package com.v2t.puellamagi.foundation.physics;

/** 以格和游戏刻为单位。沿约束方向计算单向弹簧的冲量，松弛和分离时不产生反向吸附。 */
public record 弹性约束(double 刚度, double 阻尼, double 限速) {
    /** 材料承受限速前的力。冲量上限只用于保护实体运动。 */
    public double 拉力(double extension, double rate) {
        return extension <= 0 ? 0 : Math.max(0, 刚度 * extension + 阻尼 * rate);
    }

    public double 冲量(double force, double inverseMass) {
        return inverseMass <= 0 ? 0 : Math.min(force, 限速) / Math.max(1, inverseMass);
    }

    public double 增速(double impulse, double response, double speed) {
        return Math.min(impulse * response, Math.max(0, 限速 - speed));
    }
}
