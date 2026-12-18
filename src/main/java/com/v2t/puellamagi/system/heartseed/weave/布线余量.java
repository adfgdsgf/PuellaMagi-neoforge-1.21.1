package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.energy.转换效率;

/** 预算和线材都以整段计费。同一份线材分成多笔时只在总长上取整一次。 */
public record 布线余量(double 可用, double 上限) {
    public static final 布线余量 无限 = new 布线余量(Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY);
    public boolean 有限() { return Double.isFinite(上限); }

    public static 布线余量 计算(double limit,double used,int reclaimed,int unit,double length,转换效率 efficiency) {
        double free = Math.max(0,limit-Math.max(0,used-efficiency.所需出力(reclaimed)));
        // 先取可支付的整数额度，再换算净出力。整幅图只在合计后进位一次。
        return new 布线余量(可铺(free,unit,length,efficiency),可铺(limit,unit,length,efficiency));
    }

    private static double 可铺(double gross,int unit,double length,转换效率 efficiency) {
        var net = efficiency.可用(new 能量预算(0,Math.floor(Math.max(0,gross))));
        return Math.floor(net.出力()/unit)*length;
    }

    public enum 状况 { 可布设, 暂占, 超限 }
    public 状况 判定(double distance) {
        if (distance > 上限) return 状况.超限;
        return distance > 可用 ? 状况.暂占 : 状况.可布设;
    }
}
