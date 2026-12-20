package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.physics.位置追随;
import net.minecraft.world.phys.Vec3;

/** 只记录控制来源与参照，速度、实际落点和外界冲量由场内的魔力团持有。 */
public record 操纵意图(方式 模式,double 距离,Vec3 锚点,施放参照 参照) {
    public enum 方式 {
        收回,随行,引导,自由,停驻,发射,临场;
        boolean 接手中() {return this==随行 || this==引导;}
    }
    static final 操纵意图 空=new 操纵意图(方式.收回,0,Vec3.ZERO,null);

    public 操纵意图 {
        if (模式 != 方式.收回) java.util.Objects.requireNonNull(参照);
    }

    static 操纵意图 引出(施放参照 参照) {return new 操纵意图(方式.随行,参照.初距(),Vec3.ZERO,参照);}
    private 操纵意图 跟随(double 新距) {return new 操纵意图(方式.随行,新距,Vec3.ZERO,参照);}
    boolean 接手中() { return 模式.接手中(); }
    操纵意图 接手() {return new 操纵意图(方式.引导,距离,Vec3.ZERO,参照);}
    private 操纵意图 自由() {return new 操纵意图(方式.自由,距离,Vec3.ZERO,参照);}
    操纵意图 放手() {return 模式==方式.引导?自由():this;}
    操纵意图 发射(Vec3 落点) {return new 操纵意图(方式.发射,距离,落点,参照);}
    操纵意图 定点(Vec3 当前) {
        return new 操纵意图(方式.停驻,距离,当前,参照);
    }
    操纵意图 驻留(Vec3 当前) {
        return 模式==方式.停驻?跟随(距离):定点(当前);
    }
    操纵意图 调距(int 方向,double 最近,double 最远) {
        double 新=Math.clamp(距离+方向*.5,参照.方案().布置().isPresent()?0:最近,最远);
        return 模式==方式.引导?跟随(新).接手():跟随(新);
    }

    Vec3 目标(Vec3 随行点) {
        return switch(模式) {
            case 停驻,发射,临场 -> 锚点;
            case 随行,引导 -> 随行点;
            case 自由,收回 -> null;
        };
    }

    record 一步(Vec3 速度,操纵意图 后续) {}

    /** 停驻要刹车，直发只借用推力加速，接触或达到发射速度后交给惯性。 */
    一步 推进(位置追随 推力,Vec3 位置,Vec3 原速,Vec3 随行点,boolean 受扰) {
        if(模式!=方式.发射)
            return new 一步(推力.驱动(位置,原速,目标(随行点)),this);
        if(受扰) return new 一步(原速,自由());
        var 步=推力.穿过(位置,原速,锚点);
        return new 一步(步.速度(),步.完成()?自由():this);
    }
}
