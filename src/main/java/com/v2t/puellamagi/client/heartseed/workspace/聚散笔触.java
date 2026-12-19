package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.foundation.client.surface.编辑空间;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** 定点推拉。每帧从同一原稿出发，力度决定相对分配和雾在承载面上的收放。 */
final class 聚散笔触 {
    private final 魔力分布 原;
    private final int 组;
    private final 编辑空间 空间;
    private final Vec3 锚,落点;
    private final double 初始强度;
    private final 投影选区 选区;
    final 操作表面.笔圈 圈;

    聚散笔触(魔力分布 原,int 组,操作表面 面,雾团画笔 笔,Vec3 指针) {
        this.原=原;
        this.组=组;
        空间=面.操作();
        选区=new 投影选区(原,组,空间,指针,外沿->笔.半径());
        圈=选区.圈;
        锚=空间.聚散中心(指针,选区.重心==null?原.中心(组):选区.重心);
        落点=选区.重心==null?null:空间.放置(锚);
        初始强度=强度(原);
    }

    private double 强度(魔力分布 图) {
        return 落点==null?0:图.强度(原.各份().get(组).所属(),落点,1);
    }

    double 浓淡变化(魔力分布 图) {
        double 现=强度(图);
        return 现+初始强度==0?0:(现-初始强度)/(现+初始强度);
    }

    魔力分布 推拉(double 程度) {
        if(程度==0 || 落点==null) return 原;
        var 图=原.渐变(组,选区::影响,程度);
        return 图.逐点移动(组,选区,(i,点)->{
            double 倍率=收放倍率(选区.距离比(i)*(1-选区.完整度),程度);
            var 目标=锚.lerp(空间.工作点(点),倍率);
            var 新=空间.移动(点,目标,魔力分布.扩散半径);
            return 新==null?点:新;
        });
    }

    static double 收放(double 比,double 程度) {return 比*收放倍率(比,程度);}

    /** 圈心上的点也有深度，直接求比例，无需除以零距离。 */
    private static double 收放倍率(double 比,double 程度) {
        if(比>=1 || 程度==0) return 1;
        double 余=1-比;
        if(程度>0) return 1/(1+程度*余*余);
        double 力=-程度;
        return 2*(1+力)/(1+2*比*力+sqrt(1+4*力*比*余));
    }
}
