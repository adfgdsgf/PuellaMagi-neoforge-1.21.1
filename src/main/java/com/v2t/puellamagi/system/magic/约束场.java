package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.foundation.geometry.扫过时长;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.physics.环境动力.引导;
import com.v2t.puellamagi.foundation.physics.路径约束;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 线段在接触域中导向。点的影响域可以大于实体，只有牵引读到外层。 */
public record 约束场(double 冲量,double 限速,double 点半径) {
    public 约束场 {
        if(!(冲量>=0 && 限速>=0 && 点半径>=0 && Double.isFinite(冲量+限速+点半径)))
            throw new IllegalArgumentException("无效的约束参数");
    }

    static 路径约束 路径(球组 形,Vec3 原点) {
        var 列=形.各球();
        return new 路径约束(原点.add(列.getFirst().偏移()),原点.add(列.getLast().偏移()));
    }

    引导 取样(Entity 物,Vec3 速度,球组 形,Vec3 原点,double 接触,java.util.function.Function<Vec3,路径约束> 接触路径) {
        if(冲量<=0) return null;
        var 首=形.各球().getFirst();
        if(形.各球().size()!=1 || 点半径<=首.半径())
            return 接触>0?new 引导(接触路径.apply(物.getBoundingBox().getCenter()),冲量,限速,接触):null;
        var 盒=物.getBoundingBox();
        double 外延=点半径-首.半径();
        var 经过=扫过时长.扫过(形,原点,盒,速度,外延);
        if(经过.时长()<=0) return null;
        var 路=路径(形,原点);
        var 起=路.起点();
        var 近=盒.move(速度.scale(经过.首入()+经过.时长()*.5));
        double 距离=Math.sqrt(近.distanceToSqr(起));
        double u=Math.clamp((距离-首.半径())/外延,0,1);
        double 比例=经过.时长()*(1-u*u*(3-2*u));
        if(比例<=0) return null;
        // 实际通路受方块碰撞形状约束。检测当前中心，不能靠下一步的预测绕过墙。
        if(盒.distanceToSqr(起)>0 && 物.level().clip(new ClipContext(起,盒.getCenter(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,物)).getType()==HitResult.Type.BLOCK) return null;
        return new 引导(路,冲量,限速,比例,点半径);
    }
}
