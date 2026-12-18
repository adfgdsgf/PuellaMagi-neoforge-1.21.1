package com.v2t.puellamagi.foundation.growth;

import java.util.HashMap;
import java.util.Map;

/** 一份连续过程只保留当刻需求和未发布的结果。同一通道重复上报、拆段或分帧不叠加。 */
public final class 修习过程 {
    private final Map<String,Double> 当前 = new HashMap<>();
    private final Map<String,Map<String,Double>> 并发 = new HashMap<>();
    private final Map<String,Double> 外载 = new HashMap<>();
    private final Map<String,Double> 已有;
    private boolean 改变;

    public 修习过程(修习记录 起点) { 已有 = new HashMap<>(起点.各项()); }

    public void 承受(String 通道, double 需求) {
        if (需求 > 0 && Double.isFinite(需求)) 当前.merge(通道, 需求, Math::max);
    }

    /** 不同来源共同承担同一项预算。同一来源在本刻被多次求值仍只算峰值。 */
    public void 调动(String 通道, String 来源, double 需求) {
        if (需求 > 0 && Double.isFinite(需求))
            并发.computeIfAbsent(通道, 键 -> new HashMap<>()).merge(来源,需求,Math::max);
    }

    /** 维持结构与承接外力是两种真实贡献，分别取峰值后再叠加。 */
    public void 受力(String 通道, double 需求) {
        if (需求 > 0 && Double.isFinite(需求)) 外载.merge(通道,需求,Math::max);
    }

    public boolean 有输入() { return !当前.isEmpty() || !外载.isEmpty() || !并发.isEmpty(); }

    public void 推进(double 时长) {
        并发.forEach((通道, 各源) -> {
            double 合计 = 0;
            for (double 数值 : 各源.values()) 合计 += 数值;
            承受(通道, 合计);
        });
        并发.clear();
        外载.forEach((通道, 需求) -> 当前.merge(通道,需求,Double::sum));
        外载.clear();
        当前.forEach((通道, 需求) -> {
            double 原值 = 已有.getOrDefault(通道, 0d);
            double 结果 = 修习规律.推进(原值, 需求, 时长);
            if (结果 > 原值) {
                已有.put(通道, 结果);
                改变 = true;
            }
        });
        当前.clear();
    }

    public boolean 有变化() { return 改变; }

    public 修习记录 发布() {
        改变 = false;
        return new 修习记录(已有);
    }
}
