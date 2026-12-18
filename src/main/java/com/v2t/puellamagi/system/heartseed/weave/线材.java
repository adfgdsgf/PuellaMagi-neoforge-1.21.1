package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.foundation.rope.绳材;

/** 出线时将魔力转成物性。已成形的线只引用这份不可变结果，换手、收放和断裂不重新生成。 */
record 线材(注入 魔力, 绳材 物性, long 万分比) {
    线材(注入 power,绳材 rope) { this(power,rope,10000); }
    double 用量() { return 魔力.用量()*(double)万分比/10000.0; }
    int 单段出力(int base) {
        long units = (long)base * 魔力.用量();
        // 旧方案跨服或组合极端刻度时，先判饱和，防止整数乘法溢出后费用反而降低。
        if (units > 0 && 万分比 > Integer.MAX_VALUE*10000L/units) return Integer.MAX_VALUE;
        return (int)Math.ceilDiv(units*万分比,10000L);
    }
    线材 {
        if (物性.截面().面积() != 魔力.股数()) throw new IllegalArgumentException("Inconsistent thread area");
    }

    int 股数() { return 魔力.股数(); }
    double 直径() { return 2 * 物性.半径(); }

    record 注入(int 股数, int 投入) {
        注入 {
            if (股数 < 1 || 投入 < 1) throw new IllegalArgumentException("Invalid thread input");
        }

        boolean 超限() { return 投入 > 心之种配置.档数.get(); }
        int 用量() { return Math.multiplyExact(股数,投入); }
        int 占用(int segments) { return 线材.占用((long)segments * 用量()); }
        float 魔耗(int segments) { return 线材.魔耗((long)segments * 用量()); }

        受拉材料.截面 截面(double strength, double bonus, double yieldRatio, double ductility) {
            var material = new 受拉材料(strength * (1 + (投入 - 1) * bonus), yieldRatio, ductility);
            return new 受拉材料.截面(material, 股数);
        }

        线材 凝成() { return 丝线参数.默认.生成(this); }
    }

    static int 段数(double length) { return 段数(length,心之种配置.每段长度.get()); }
    static int 段数(double length,int size) { return (int)Math.ceil(length / size); }
    static int 占用(double units) { return (int)Math.min(Integer.MAX_VALUE,Math.ceil(units * 心之种配置.每段出力.get())); }
    static float 魔耗(double units) { return (float)(units * 心之种配置.每段魔耗.get()); }
}
