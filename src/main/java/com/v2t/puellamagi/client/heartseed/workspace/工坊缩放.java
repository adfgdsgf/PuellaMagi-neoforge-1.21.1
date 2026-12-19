package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.光幕作品;

/** 一次 Shift 握持只改变开始时的那团雾，松开时合并成一次撤回。 */
final class 工坊缩放 {
    private final 光幕作品 起稿;
    private final 工坊幕 幕;
    private final int 组;
    private double 刻度;
    private 光幕作品 当前;

    工坊缩放(光幕作品 起稿,工坊幕 幕,int 组) {
        this.起稿=当前=起稿;
        this.幕=幕;
        this.组=组;
    }
    光幕作品 当前() {return 当前;}
    void 滚动(雾团操作 操作,double 增量) {
        double 新=刻度+增量;
        double 倍=Math.exp(新*.086);
        if(!Double.isFinite(倍) || 倍<=0) return;
        var 稿=倍==1?起稿:起稿.加工(操作.调整(起稿.雾(),组,幕,倍));
        if(!稿.有效()) return;
        当前=稿;
        刻度=新;
    }
}
