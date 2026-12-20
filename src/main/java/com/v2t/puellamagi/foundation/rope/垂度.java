package com.v2t.puellamagi.foundation.rope;

/** 只允许重力逐步释放余量，收紧时以当前跨度为硬约束。位移按弦的最大法向偏移计。 */
public final class 垂度 {
    private double 位移, 速度;
    private 帧 当前 = 帧.绷紧;

    public record 帧(double 上刻,double 本刻) {
        /** 仅用于没有运动历史的静力求解。运行中的绳即使停稳也保留上次真实位移。 */
        public static final 帧 平衡 = new 帧(-1,-1);
        public static final 帧 绷紧 = new 帧(0,0);

        public double 展开长度(double span,double rest,double partial) {
            if (rest<=span || equals(平衡)) return rest;
            double offset = 偏移(partial);
            return Math.min(rest,Math.hypot(span,2*offset));
        }
        private double 偏移(double partial) { return 上刻+(本刻-上刻)*partial; }
    }

    public 帧 当前帧() { return 当前; }

    private static double 上限(double span,double rest) {
        return Math.sqrt(Math.max(0,(rest-span)*(rest+span)))*.5;
    }

    public 帧 推进(double span,double rest) {
        return 积分(上限(span,rest),1);
    }

    private 帧 积分(double limit,double dt) {
        double old=位移;
        double fall=old+(速度+线形.重力*dt*.5)*dt;
        位移=Math.min(limit,fall);
        速度=fall<limit ? 速度+线形.重力*dt : 0;
        当前=位移==0 && old==0 ? 帧.绷紧 : new 帧(old,位移);
        return 当前;
    }

    public void 清空() {
        位移=速度=0;
        当前=帧.绷紧;
    }

    /** 实体和绳索独立到达。只在本机实际出现余量之后开始下落，不能超前于权威帧。 */
    public static final class 跟踪 {
        private final 垂度 运动=new 垂度();
        private double 上次=Double.NaN,帧起点;
        private 帧 样本;

        public 帧 采样(double time,帧 frame,double span,double rest) {
            double limit=上限(span,rest);
            // 缺包或服务器减速时，同一对样本只内插一次。
            if (!frame.equals(样本) || time<上次) {
                样本=frame;
                帧起点=Math.floor(time);
            }
            if (!frame.equals(帧.平衡)) limit=Math.min(limit,frame.偏移(Math.min(1,time-帧起点)));
            if (Double.isNaN(上次) || time<上次) {
                运动.位移=limit;
                运动.速度=0;
                上次=time;
            }
            double dt=time-上次;
            上次=time;
            // 同一时刻重复绘制（如多渲染通道）不能重置速度。
            if (dt==0 && 运动.位移<=limit) return new 帧(运动.位移,运动.位移);
            return 运动.积分(limit,dt);
        }
    }
}