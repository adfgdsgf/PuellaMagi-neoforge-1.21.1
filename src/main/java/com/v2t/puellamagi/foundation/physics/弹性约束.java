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

    /** 回弹沿当前自由度积分至本刻末或首次松弛。v² + ω²x² 为无耗散时的能量上界。
     * 采用本刻扣除阻尼后的有效刚度 F/x，阻尼不能凭空增加回弹能量。 */
    public double 释能冲量(double extension, double rate, double force, double inverseMass) {
        if (extension <= 0 || force <= 0 || inverseMass <= 0) return 0;
        double omega = Math.sqrt(Math.min(刚度,force/extension) * inverseMass);
        double speed = Math.max(0,-rate);
        double reserve = omega * extension;
        double phase = Math.min(omega,Math.atan2(reserve,speed));
        return Math.max(0,reserve*Math.sin(phase)-speed*(1-Math.cos(phase)))/inverseMass;
    }

    public double 冲量余量(double response,double speed) {
        return response <= 0 ? Double.POSITIVE_INFINITY : Math.max(0,限速-speed)/response;
    }

    public double 增速(double impulse, double response, double speed) {
        return Math.min(impulse,冲量余量(response,speed))*response;
    }
}
