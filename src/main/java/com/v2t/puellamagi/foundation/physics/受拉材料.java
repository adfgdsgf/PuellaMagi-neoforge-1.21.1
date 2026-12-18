package com.v2t.puellamagi.foundation.physics;

/** 工程应力与工程应变。屈服后线性强化，卸载沿原弹性斜率返回，永久伸长不做回弹功。 */
public record 受拉材料(double 单位强度, double 屈服比, double 延展率) {
    public 受拉材料(double strength) { this(strength,1,0); }
    public 受拉材料 {
        if (!(单位强度 > 0 && Double.isFinite(单位强度) && 屈服比 > 0 && 屈服比 <= 1
                && 延展率 >= 0 && Double.isFinite(延展率)) || (延展率 > 0 && 屈服比 == 1))
            throw new IllegalArgumentException("Invalid tensile material");
    }

    public record 截面(受拉材料 材料, double 面积) {
        public 截面 {
            if (!(面积 > 0 && Double.isFinite(面积))) throw new IllegalArgumentException("Invalid area");
        }

        public double 半径(double unitRadius) { return unitRadius * Math.sqrt(面积); }
        public double 极限拉力() { return 材料.单位强度 * 面积; }
        public double 相对负荷(double tension) { return Math.max(0,tension) / 极限拉力(); }
        public boolean 断裂(double tension) { return tension >= 极限拉力(); }
        public double 屈服拉力() { return 极限拉力() * 材料.屈服比; }

        public double 刚度(double modulus, double length) {
            if (!(length > 0 && modulus > 0)) throw new IllegalArgumentException("Non-positive length or modulus");
            return modulus * 面积 / length;
        }

        public double 弹性势能(double modulus,double length,double span) {
            return 曲线(modulus).储能(length,span,0);
        }

        public double 断裂应变(double modulus) { return 材料.单位强度/modulus + 材料.延展率; }

        /** 仅供弹性释放和断丝表现。塑性功不可回收。 */
        public double 剩余弹性功(double modulus, double length, double tension) {
            double limit = 极限拉力();
            return Math.max(0, (limit*limit - tension*tension) / (2*刚度(modulus,length)));
        }

        public 拉伸曲线 曲线(double modulus) { return new 拉伸曲线(this,modulus); }
    }
}
