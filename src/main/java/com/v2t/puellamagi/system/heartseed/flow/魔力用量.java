package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.energy.能量预算;

/** 每团占用一份出力。延展增加维持所需的魔力，按实际路径格数计算，不记录鼠标行程。 */
public record 魔力用量(int 份数,double 延展) {
    public double 供给份量() {return 份数+延展;}
    static 能量预算 每份() {
        return 心之种配置.魔力流率().持续(心之种配置.操纵.出力().get());
    }

    能量预算 维持(能量预算 单份) {
        return new 能量预算(单份.总量()*供给份量(),单份.出力()*份数);
    }

    double 可增加(double 可用,能量预算 单份) {
        return Math.max(0,可用/单份.总量()-供给份量());
    }
}
