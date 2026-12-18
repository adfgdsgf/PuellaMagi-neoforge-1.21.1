package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.system.heartseed.cost.施法计量;
import com.v2t.puellamagi.foundation.energy.转换效率;

/** 预算和线材都以整段计费。同一份线材分成多笔时只在总长上取整一次。 */
public record 布线余量(double 可用, double 上限) {
    public static final 布线余量 无限 = new 布线余量(Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY);
    public boolean 有限() { return Double.isFinite(上限); }

    public static 布线余量 计算(double limit,double used,int reclaimed,int unit,double length,转换效率 efficiency) {
        return 计算(limit,used,reclaimed,unit,length,new 施法计量(efficiency,1));
    }

    static 布线余量 计算(double 上限, double 已用, int 归还, int 单位, double 段长, 施法计量 计量) {
        double 空闲 = Math.max(0, 上限 - Math.max(0, 已用 - 计量.占用(归还)));
        return new 布线余量((计量.可用出力(空闲) / 单位) * 段长, (计量.可用出力(上限) / 单位) * 段长);
    }

    public enum 状况 { 可布设, 暂占, 超限 }
    public 状况 判定(double distance) {
        if (distance > 上限) return 状况.超限;
        return distance > 可用 ? 状况.暂占 : 状况.可布设;
    }
}
