package com.v2t.puellamagi.foundation.physics;

/** 有限行程的耗能接触。以法向动能和剩余可压距离求解，不涉及伤害阈值。 */
public record 压缩制动(double 阻力,double 行程) {
    public 压缩制动 {
        if(!(阻力>=0 && 行程>=0 && Double.isFinite(阻力+行程))) throw new IllegalArgumentException("无效压缩参数");
    }

    public record 结果(double 压入,double 末速,double 耗散功,boolean 仍在压缩) {
        /** 原版落距是累积量。按尚未耗散的法向动能份额保留，后续自由落体仍能继续积累。 */
        public double 剩余落距(double 落距,double 入速) {
            return 坠落制动.按余速(落距,入速,末速);
        }
    }

    public 结果 推进(接触运动 接触,double 质量,double 时间) {
        double v=接触.法向速度();
        if(!(v>0 && 质量>0 && 时间>0 && 行程>0 && 阻力>0))
            return new 结果(0,v,0,false);
        double 能量=接触.撞停能量(质量,0);
        double 减速=阻力/质量;
        double 停时=v/减速;
        double 时=Math.min(时间,停时);
        double 路=时*(v-.5*减速*时);
        double 压入=Math.min(行程,路);
        double 功=Math.min(能量,阻力*压入);
        boolean 继续=时间<停时 && 路<行程;
        double 末速=继续 ? v-减速*时 : 路<=行程 ? 0 : Math.sqrt(2*(能量-功)/质量);
        return new 结果(压入,末速,功,继续);
    }
}
