package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;
import java.util.List;

/** 同一步的外力先按方向合成，再对结果施加阻力。静止介质的阻力只消耗相对运动。 */
public record 环境动力(Vec3 推进冲量,double 阻滞冲量,double 衰减率) {
    public static final 环境动力 空=new 环境动力(Vec3.ZERO,0,0);

    public 环境动力 合并(环境动力 另,double 时间) {
        return new 环境动力(推进冲量.add(另.推进冲量.scale(时间)),阻滞冲量+另.阻滞冲量*时间,衰减率+另.衰减率*时间);
    }

    public Vec3 求速(Vec3 原速,double 质量,double 巡航速度) {
        return 求速(原速,质量,巡航速度,Vec3.ZERO,List.of());
    }

    public record 引导(路径约束 路径,double 冲量,double 限速,double 时长,double 尺度) {
        public 引导(路径约束 路径,double 冲量,double 限速,double 时长) {this(路径,冲量,限速,时长,0);}
    }

    public Vec3 求速(Vec3 原速,double 质量,double 巡航速度,Vec3 中心,List<引导> 约束) {
        return 求速(原速,质量,巡航速度,中心,约束,Vec3.ZERO);
    }

    public Vec3 求速(Vec3 原速,double 质量,double 巡航速度,Vec3 中心,List<引导> 约束,Vec3 行走) {
        if(!(质量>0)) return 原速;
        var 速度=推进(原速,质量,巡航速度);
        if(!约束.isEmpty()) {
            // 同一预测速度上分担修正，重叠处不能重复消掉同一份横向惯性。
            var 总=Vec3.ZERO;
            double 权重=0;
            for(var 项:约束) {
                var 驱动=new 位置追随(质量,项.冲量,项.限速);
                总=总.add(项.路径.修正(中心,速度,驱动,项.尺度,行走).scale(项.时长));
                权重+=项.时长;
            }
            速度=速度.add(总.scale(1/Math.max(1,权重)));
        }
        return 阻滞(速度,质量);
    }

    private Vec3 推进(Vec3 原速,double 质量,double 巡航速度) {
        var 速度=原速;
        if(推进冲量.lengthSqr()>0) {
            var 轴=推进冲量.normalize();
            // 只补足沿施力轴的速度，侧向惯性、已有的超速均保留。
            double 余量=Math.max(0,巡航速度-原速.dot(轴));
            速度=new 速度修正(原速,原速.add(轴.scale(余量))).施力(质量,推进冲量.length());
        }
        return 速度;
    }

    private Vec3 阻滞(Vec3 速度,double 质量) {
        if(阻滞冲量<=0) return 速度;
        // 低速下按停留时间衰减。高速下受可用冲量限制，轻物不会在一步内被吸死。
        var 余速=速度.scale(Math.exp(-衰减率));
        return new 速度修正(速度,余速).施力(质量,阻滞冲量);
    }
}
