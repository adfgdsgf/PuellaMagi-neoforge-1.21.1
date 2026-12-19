package com.v2t.puellamagi.foundation.physics;

import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.球组扫掠;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.world.移动表面;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.Optional;

/** 在下表面展开等厚材料。先占用接触面下方的空间，只有被地形挡住的厚度才会抬高上表面。 */
public final class 承托展开 {
    public record 截面(Vec3 中心,球组 轮廓) {}
    private final Vec3 原点;
    private final 球组 原形;
    private final double 半径,下限;
    private final Vec3[] 偏移;

    private 承托展开(Vec3 原点,球组 原形,double 半径,double 下限) {
        this.原点=原点;
        this.原形=原形;
        this.半径=半径;
        this.下限=下限;
        偏移=原形.各球().stream().map(球组.球::偏移).toArray(Vec3[]::new);
    }

    public static boolean 贴底(AABB 参照,Vec3 中心,球组 形) {
        double 径=形.各球().getFirst().半径();
        if(Math.abs(中心.y+径-参照.minY)>移动表面.探距) return false;
        for(var 球:形.各球()) {
            if(Math.abs(球.偏移().y)>移动表面.探距 || 球.半径()!=径) return false;
        }
        return true;
    }

    /** 从上向下扫到实际支撑面，楼梯、半砖、边缘与平地使用同一份碰撞形状。 */
    public static Optional<承托展开> 求解(碰撞场景 场景,AABB 参照,Vec3 中心,球组 形) {
        double 径=形.各球().getFirst().半径();
        var 上=中心.add(0,2*径,0);
        var 路=new 球组扫掠<Void>(形,上,中心);
        路.检查(场景);
        var 起点=路.位置();
        double 升=起点.y-中心.y;
        if(升>移动表面.探距) {
            // 墙面与低顶都必须留出实际体积。空间不足时不提交会挤入实体的形状。
            var 净空=参照.expandTowards(0,升,0);
            boolean[] 受阻={false};
            场景.收集(形.范围(起点).minmax(净空),块->{
                if(净空.intersects(块) || 形.相交(起点,块.deflate(移动表面.探距))) 受阻[0]=true;
            });
            if(受阻[0]) return Optional.empty();
        }
        return Optional.of(new 承托展开(中心,形,径,起点.y-径));
    }

    public double 抬升() {return 下限+半径-原点.y;}

    public 截面 初始() {
        // 首帧建立切面。两侧尚无净空时，厚度不超过碰撞查询的精度。
        double 径=移动表面.探距*.5;
        return new 截面(原点.add(0,半径-径,0),截形(径));
    }

    private 球组 截形(double 径) {
        if(径==半径) return 原形;
        var 各径=new double[偏移.length];
        Arrays.fill(各径,径);
        return 原形.变形(偏移,各径);
    }

    public 截面 推进(球组 当前,位置追随 推力) {
        double 旧=当前.各球().getFirst().半径();
        double 比例=推力.复位比例(原形.范围(Vec3.ZERO).getSize()*.5,1);
        double 径=旧+(半径-旧)*比例;
        // 把下一步小到无法带动载物的尾差合入本步，保持切面和足底同步。
        if(2*(半径-径)*比例<=移动表面.最小行程) 径=半径;
        double 底=Math.max(下限,原点.y+半径-2*径);
        return new 截面(new Vec3(原点.x,底+径,原点.z),截形(径));
    }

    public boolean 完成(截面 步) {return 步.轮廓()==原形;}
}
