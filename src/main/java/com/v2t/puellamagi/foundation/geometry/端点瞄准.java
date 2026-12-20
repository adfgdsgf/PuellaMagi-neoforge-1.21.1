package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;

/** 锁定长度、仰角后的端点沿水平圆周运动。用视线夹角衡量屏幕上离准星多远。 */
record 端点瞄准(Vec3 眼到圆心,Vec3 视线,Vec3 起始半径) {
    /** 从当前端点沿靠近准星的一侧找最近位置，侧看时不直接跳到圆的另一面。 */
    double 转角() {
        double 半径=起始半径.horizontalDistance();
        if(半径<=球形摆放.间隙) return 0;
        double 趋势=靠近趋势(起始半径);
        if(趋势==0) {
            // 正对和正背的导数都为零。仅在对侧更接近准星时翻到对侧。
            var 当前=眼到圆心.add(起始半径).normalize();
            var 对侧=眼到圆心.subtract(起始半径).normalize();
            return 视线.dot(对侧)>视线.dot(当前)?Math.PI:0;
        }
        double 向=Math.signum(趋势);
        double 左=0,右=0;
        // 四分之一圈内再看一次中间方向，先确定当前投影弧上的极值区间。
        while(右<Math.PI) {
            右+=Math.PI/4;
            if(靠近趋势(横转(起始半径,向*右))*向<=0) break;
            左=右;
        }
        while((右-左)*半径>球形摆放.间隙) {
            double 中=(左+右)/2;
            if(靠近趋势(横转(起始半径,向*中))*向>0) 左=中;
            else 右=中;
        }
        return 向*左;
    }

    // 对视线夹角的余弦求导。只需要符号，省去恒正的分母。
    private double 靠近趋势(Vec3 径) {
        var 到端=眼到圆心.add(径);
        var 切向=new Vec3(径.z,0,-径.x);
        return 视线.dot(切向)*到端.lengthSqr()-视线.dot(到端)*到端.dot(切向);
    }

    static Vec3 横转(Vec3 向量,double 弧) {
        double 正=Math.sin(弧),余=Math.cos(弧);
        return new Vec3(向量.x*余+向量.z*正,向量.y,向量.z*余-向量.x*正);
    }
}
