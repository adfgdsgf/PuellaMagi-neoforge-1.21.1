package com.v2t.puellamagi.foundation.physics;

/** 标称抗拉强度按单位截面给出。负荷 1 表示达到标称值，韧性是相对于此值的断裂倍率。 */
public record 受拉材料(double 单位强度, double 韧性) {
    public 受拉材料 {
        if (!(单位强度 > 0 && 韧性 > 0 && Double.isFinite(单位强度 * 韧性)))
            throw new IllegalArgumentException("Invalid tensile material");
    }

    public record 截面(受拉材料 材料, double 面积) {
        public 截面 {
            if (!(面积 > 0 && Double.isFinite(面积))) throw new IllegalArgumentException("Invalid area");
        }

        /** 同材质各股并联，沿线各段串联。 */
        public double 刚度(double modulus, double length) {
            if (!(length > 0 && modulus > 0)) throw new IllegalArgumentException("Non-positive length or modulus");
            return modulus * 面积 / length;
        }

        public double 弹性势能(double modulus, double length, double span) {
            double extension = Math.max(0,span-length);
            return .5 * 刚度(modulus,length) * extension * extension;
        }

        /** 按弹性势能 F²/(2k) 求从现有拉力到断裂还可吸收的功。 */
        public double 剩余弹性功(double modulus, double length, double tension) {
            double limit = 极限拉力();
            return Math.max(0, (limit*limit - tension*tension) / (2*刚度(modulus,length)));
        }

        public double 半径(double unitRadius) { return unitRadius * Math.sqrt(面积); }
        public double 标称拉力() { return 材料.单位强度 * 面积; }
        public double 极限拉力() { return 标称拉力() * 材料.韧性; }
        public double 相对负荷(double tension) { return Math.max(0, tension) / 标称拉力(); }
        public boolean 断裂(double tension) { return tension >= 极限拉力(); }
    }
}
