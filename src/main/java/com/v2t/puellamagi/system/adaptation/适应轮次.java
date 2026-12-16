package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.适应快照;
import com.v2t.puellamagi.core.config.适应配置;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 成长以完整轮次为准，未满一轮的部分仅保留解析时间。 */
public final class 适应轮次 {
    private 适应轮次() {}

    public static int 满轮数() {
        return 满轮数(适应配置.获取每次适应强化百分比());
    }

    static int 满轮数(double 每轮份额) {
        return BigDecimal.ONE.divide(BigDecimal.valueOf(每轮份额), 0, RoundingMode.CEILING).intValueExact();
    }

    public static double 渐进进度(适应快照 状态, String 旧进度键) {
        // 旧快照可能只有成果进度，没有轮次。回退到首轮以内时成果已撤回。
        if (状态.已完成总轮数() == 0) {
            return 状态.已获得成果().isEmpty() ? 0 : Math.min(1, 状态.已完成成果状态().getDouble(旧进度键));
        }
        return 进度(状态.已完成总轮数());
    }

    public static double 进度(int 完成轮数) {
        return Math.min(1.0D, 完成轮数 * 适应配置.获取每次适应强化百分比());
    }

    static boolean 已形成(com.v2t.puellamagi.api.adaptation.I适应成果 成果, int 完成轮数) {
        return 完成轮数 >= (成果.逐轮增强() ? 1 : 满轮数());
    }

    static double 每刻衰减(int 等级) {
        return 衰减轮数(等级, 适应配置.获取基础衰减比例(), 适应配置.获取每级衰减倍率())
                / 适应配置.获取衰减间隔tick();
    }

    static double 衰减轮数(int 等级, double 基础比例, double 每级倍率) {
        if (基础比例 == 0) return 0;
        return 满轮数() * Math.min(1, 基础比例 * Math.pow(每级倍率, Math.max(0, 等级 - 1)));
    }
}
