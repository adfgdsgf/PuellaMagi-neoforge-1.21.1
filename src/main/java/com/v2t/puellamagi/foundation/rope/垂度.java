package com.v2t.puellamagi.foundation.rope;

/** 松开时材料受重力逐步离开绷紧路径，收紧时以当前余长为硬约束。只传递尚未落稳的两帧。 */
public final class 垂度 {
    private double 位移, 速度;
    private 帧 当前 = 帧.绷紧;

    public record 帧(double 上刻,double 本刻) {
        public static final 帧 平衡 = new 帧(-1,-1);
        public static final 帧 绷紧 = new 帧(0,0);

        /** 展开跨段后，索长与跨度限定了垂直于弦的最大偏移。反算本刻可铺开的长度。 */
        public double 展开长度(double span,double rest,double partial) {
            if (rest<=span || equals(平衡)) return rest;
            double offset = 上刻+(本刻-上刻)*partial;
            return Math.min(rest,Math.hypot(span,2*offset));
        }
    }

    public 帧 当前帧() { return 当前; }

    public 帧 推进(double span,double rest) {
        double old=位移;
        double limit=Math.sqrt(Math.max(0,(rest-span)*(rest+span)))*.5;
        double fall=old+速度+线形.重力*.5;
        位移=Math.min(limit,fall);
        速度=fall<limit ? 速度+线形.重力 : 0;
        当前=limit==0 ? 帧.绷紧 : 位移==limit && 位移==old ? 帧.平衡 : new 帧(old,位移);
        return 当前;
    }

    public void 清空() {
        位移=速度=0;
        当前=帧.绷紧;
    }
}