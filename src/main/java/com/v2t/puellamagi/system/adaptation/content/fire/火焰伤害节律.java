package com.v2t.puellamagi.system.adaptation.content.fire;

import com.v2t.puellamagi.system.adaptation.适应时长规则;

/** 只由实际受伤结算采样，攻击尝试和被取消事件不推进命中时钟。 */
public final class 火焰伤害节律 {
    private Long 上次命中;
    private int 基准间隔;

    public boolean 应拦截(long 时间, double 进度) {
        if (适应时长规则.火焰伤害是否免疫(进度)) return true;
        return 进度 > 0 && 基准间隔 > 0 && 上次命中 != null
                && 时间 >= 上次命中
                && 时间 - 上次命中 < 适应时长规则.计算火焰伤害间隔(基准间隔, 进度);
    }

    public void 记录实际命中(long 时间) {
        if (上次命中 != null && 时间 < 上次命中) 基准间隔 = 0;
        // 首两个实际命中确定观测基准，此后不把自身延长的间隔重新学习进去。
        if (基准间隔 == 0 && 上次命中 != null && 时间 > 上次命中) {
            基准间隔 = (int) Math.min(Integer.MAX_VALUE, 时间 - 上次命中);
        }
        上次命中 = 时间;
    }
}
