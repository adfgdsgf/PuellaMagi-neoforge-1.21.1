package com.v2t.puellamagi.system.heartseed.weave;

/** 预算和线材都以整段计费。同一份线材分成多笔时只在总长上取整一次。 */
public record 布线余量(double 可用, double 上限) {
    public static final 布线余量 无限 = new 布线余量(Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY);
    public boolean 有限() { return Double.isFinite(上限); }

    public static 布线余量 计算(double limit,double used,double reclaimed,int unit,double length) {
        double free = Math.max(0,limit-Math.max(0,used-reclaimed));
        return new 布线余量(Math.floor(free/unit)*length, Math.floor(Math.max(0,limit)/unit)*length);
    }

    public enum 状况 { 可布设, 暂占, 超限 }
    public 状况 判定(double distance) {
        if (distance > 上限) return 状况.超限;
        return distance > 可用 ? 状况.暂占 : 状况.可布设;
    }
}
