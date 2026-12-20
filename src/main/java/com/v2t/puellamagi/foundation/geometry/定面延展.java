package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 把落笔面的两条输入轴展开到 XZ 平面。鼠标不能写入高度。 */
public record 定面延展(绘制平面 平面, Vec3 起点, double 半径, Vec3 初始向量) {
    public 定面延展(绘制平面 平面,Vec3 起点,double 半径) {
        this(平面,起点,半径,Vec3.ZERO);
    }

    public static 定面延展 起于(绘制平面 面,double 半径,碰撞场景 场景) {
        var 心=面.支点(半径);
        var 落点=new 球形摆放(场景).靠近(心,心,半径).orElse(心);
        return new 定面延展(面,落点,半径);
    }

    public Optional<Vec3> 水平输入(Vec3 眼, Vec3 方向) {
        return 平面.指向(眼,方向).map(点->{
            var 初始=初始向量.multiply(1,0,1);
            var 差=点.subtract(平面.原点());
            var 法=平面.法向();
            double 横长=法.horizontalDistance();
            if(横长<1e-6) return 初始.add(差.x,0,差.z);

            // 墙面与空中也只有两个水平自由度。保留屏幕横移，把面内纵移平铺到世界纵深。
            var 正面=new Vec3(法.x/横长,0,法.z/横长);
            var 横=new Vec3(正面.z,0,-正面.x);
            var 纵=new Vec3(0,横长,0).subtract(正面.scale(法.y));
            var 纵深=平面.贴面()?正面:正面.reverse();
            return 初始.add(横.scale(差.dot(横))).add(纵深.scale(差.dot(纵)));
        });
    }
}
