package com.v2t.puellamagi.system.adaptation.content.fire;

import com.v2t.puellamagi.system.adaptation.适应时长规则;

/** 原版每刻消耗一刻，在此累计额外消耗；不反复乘以剩余时间。 */
public final class 燃烧时间消耗 {
    private double 余量;

    public int 推进(int 剩余, double 进度) {
        double 倍率 = 适应时长规则.计算火焰伤害倍率(进度);
        if (剩余 <= 0 || 倍率 == 0) {
            余量 = 0;
            return 0;
        }
        余量 += 1.0D / 倍率 - 1.0D;
        int 额外消耗 = (int) Math.min(Integer.MAX_VALUE, Math.floor(余量 + 1.0E-9D));
        余量 -= 额外消耗;
        return Math.max(0, 剩余 - 额外消耗);
    }
}
