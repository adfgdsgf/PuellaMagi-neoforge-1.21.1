package com.v2t.puellamagi.system.heartseed.cost;

import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.energy.转换效率;
import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;

/** 配置给出初始需求，熟悉后减少成形与维持所需的投入。转换效率仍独立且不超过无损。 */
public record 施法计量(转换效率 效率, double 需求比例) {
    // 通用和能力各可节省自身环节的十分之一，剩余部分始终要支付。
    public static double 比例(double 掌握) { return 1 - 掌握 * .1; }

    public static 施法计量 计算(转换效率 效率, 修习记录 记录, String 专项) {
        return new 施法计量(效率, 比例(记录.掌握(心之种成长.通用)) * 比例(记录.掌握(专项)));
    }

    public 施法计量 塑形(double 比例) { return new 施法计量(效率, 需求比例 * 比例); }

    public int 占用(double 标称) { return 效率.所需出力(标称 * 需求比例); }
    public float 消耗(double 标称) { return (float)效率.所需总量(标称 * 需求比例); }
    public int 可用出力(double 上限) {
        double 可用 = 效率.可用(new 能量预算(0, Math.max(0,Math.floor(上限)))).出力();
        int 估计 = (int)(可用 / 需求比例);
        if (估计 > 0 && 占用(估计) > 上限) return 估计 - 1;
        return 估计 < Integer.MAX_VALUE && 占用(估计 + 1) <= 上限 ? 估计 + 1 : 估计;
    }

    public <T> 转换效率.运用<T> 试算(T 性质, 能量预算 标称) {
        return 效率.试算(性质, new 能量预算(标称.总量() * 需求比例, 标称.出力() * 需求比例));
    }
}
