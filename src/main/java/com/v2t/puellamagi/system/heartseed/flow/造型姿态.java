package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.球体扫掠;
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
                var 法=边==null ? 系.转到世界(形.法向()) : 球体扫掠.离盒向量(贴点,边);
                yield 轮廓采样.铺开(形.半径(),形.展幅(),法.normalize(),贴点,边);
            }
        };
    }
}
