package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.physics.路径约束;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.相对布置;
import com.v2t.puellamagi.foundation.geometry.空间参照;
import com.v2t.puellamagi.foundation.geometry.轮廓采样;
import net.minecraft.world.phys.Vec3;

/** 形状相对于落点展开。去掉平移，移动时不重建接触域。 */
public record 造型姿态(魔力造型 形,空间参照 系,Vec3 贴点) {
    public static final 空间参照 正面=new 空间参照(Vec3.ZERO,Vec3.ZERO,0,0);
    public static final 造型姿态 初始=new 造型姿态(魔力造型.初始,正面,Vec3.ZERO);

    public static 造型姿态 取(魔力造型 形,空间参照 系,相对布置 关系) {
        if (形.类别()==魔力造型.种类.点) return new 造型姿态(形,正面,Vec3.ZERO);
        boolean 贴合=形.沿面() && 关系.贴面();
        var 局部系=new 空间参照(Vec3.ZERO,贴合?系.半轴():Vec3.ZERO,系.偏航(),系.俯仰());
        return new 造型姿态(形,局部系,贴合?关系.目标偏移(系,形.半径()):Vec3.ZERO);
    }

    /** 轮廓和施力共用同一世界朝向。贴面时取支点处的实际外法线。 */
    public Vec3 面向() {
        return (贴点.lengthSqr()>0 ? 球体扫掠.离盒向量(贴点,系.局部边界()) : 系.转到世界(形.法向())).normalize();
    }

    /** 使用当前碰撞轮廓。面的采样顺序不构成路径，曲线只取接触处的切向。 */
    public 路径约束 接触路径(球组 轮廓,Vec3 原点,Vec3 中心) {
        var 列=轮廓.各球();
        var 局部=中心.subtract(原点);
        if(形.类别()==魔力造型.种类.面) {
            var 近=列.get(轮廓.最近样本(局部)).偏移();
            var 法=贴点.lengthSqr()>0?球体扫掠.离盒向量(贴点.add(近),系.局部边界()):面向();
            return 路径约束.贴面(原点.add(近),法.lengthSqr()>0?法:面向());
        }
        var 起=列.getFirst().偏移();
        var 末=列.getLast().偏移();
        if(形.截点().size()>2) {
            double 最短=Double.POSITIVE_INFINITY;
            for(int i=1;i<列.size();i++) {
                var a=列.get(i-1).偏移();
                var b=列.get(i).偏移();
                var 跨=b.subtract(a);
                if(跨.lengthSqr()==0) continue;
                double t=Math.clamp(局部.subtract(a).dot(跨)/跨.lengthSqr(),0,1);
                double 距=局部.distanceToSqr(a.lerp(b,t));
                if(距<最短) {最短=距;起=a;末=b;}
            }
        }
        return new 路径约束(原点.add(起),原点.add(末));
    }

    public 球组 展开() {
        return switch (形.类别()) {
            case 点 -> 球组.单球(形.半径());
            case 线 -> {
                var 路=轮廓采样.沿线(形.截点());
                if(系.偏航()==0 && 系.俯仰()==0) yield 路;
                yield 路.移点(路.各球().stream().map(v->系.转到世界(v.偏移())).toArray(Vec3[]::new));
            }
            case 面 -> {
                var 边=贴点.lengthSqr()>0 ? 系.局部边界() : null;
                yield 轮廓采样.铺开(形.半径(),形.展幅(),面向(),贴点,边);
            }
        };
    }
}
