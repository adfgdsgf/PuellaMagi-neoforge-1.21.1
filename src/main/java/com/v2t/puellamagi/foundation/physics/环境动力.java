package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 同一步的外力先按方向合成，再对结果施加阻力。静止介质的阻力只消耗相对运动。 */
public record 环境动力(Vec3 推进冲量,double 阻滞冲量,double 衰减率) {
    public static final 环境动力 空=new 环境动力(Vec3.ZERO,0,0);

    public 环境动力 合并(环境动力 另,double 时间) {
        return new 环境动力(推进冲量.add(另.推进冲量.scale(时间)),阻滞冲量+另.阻滞冲量*时间,衰减率+另.衰减率*时间);
    }

    public Vec3 求速(Vec3 原速,double 质量,double 巡航速度) {
        if(!(质量>0)) return 原速;
        var 速度=原速;
        if(推进冲量.lengthSqr()>0) {
            var 轴=推进冲量.normalize();
            // 只补足沿施力轴的速度，侧向惯性、已有的超速均保留。
            double 余量=Math.max(0,巡航速度-原速.dot(轴));
            速度=new 速度修正(原速,原速.add(轴.scale(余量))).施力(质量,推进冲量.length());
        }
        if(阻滞冲量<=0) return 速度;
        // 低速下按停留时间衰减。高速下受可用冲量限制，轻物不会在一步内被吸死。
        var 余速=速度.scale(Math.exp(-衰减率));
        return new 速度修正(速度,余速).施力(质量,阻滞冲量);
    }
}
