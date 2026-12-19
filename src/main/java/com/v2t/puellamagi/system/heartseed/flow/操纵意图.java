package com.v2t.puellamagi.system.heartseed.flow;

import net.minecraft.world.phys.Vec3;

/** 只记录控制来源与参照，速度、实际落点和外界冲量由场内的魔力团持有。 */
public record 操纵意图(方式 模式,double 距离,Vec3 锚点) {
    public enum 方式 { 收回, 随行, 引导, 自由, 停驻 }
    static final 操纵意图 空=new 操纵意图(方式.收回,0,Vec3.ZERO);

    static 操纵意图 随行(double 距离) {return new 操纵意图(方式.随行,距离,Vec3.ZERO);}
    操纵意图 接手() {return new 操纵意图(方式.引导,距离,Vec3.ZERO);}
    操纵意图 放手() {return 模式==方式.引导?new 操纵意图(方式.自由,距离,Vec3.ZERO):this;}
    操纵意图 驻留(Vec3 当前) {
        return 模式==方式.停驻?随行(距离):new 操纵意图(方式.停驻,距离,当前);
    }
    操纵意图 调距(int 方向,double 最近,double 最远) {
        double 新=Math.clamp(距离+方向*.5,最近,最远);
        return 模式==方式.引导?随行(新).接手():随行(新);
    }

    Vec3 目标(Vec3 眼,Vec3 朝向) {
        return switch(模式) {
            case 停驻 -> 锚点;
            case 随行,引导 -> 眼.add(朝向.scale(距离));
            case 自由,收回 -> null;
        };
    }
}
