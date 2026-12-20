package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;

/** 沿本步相对位移合并各截面的进入和离开区间。高速度可穿过整个区域，重叠采样不重复施力。 */
public final class 扫过时长 {
    private 扫过时长() {}
    private record 区间(double 从,double 至) {}

    public record 经过(double 首入,double 时长) {
        private static final 经过 未接触=new 经过(1,0);
        private static final 经过 全程=new 经过(0,1);
    }

    public static double 测量(球组 形,Vec3 中心,AABB 盒,Vec3 位移,double 外延) {
        return 扫过(形,中心,盒,位移,外延).时长();
    }

    public static 经过 扫过(球组 形,Vec3 中心,AABB 盒,Vec3 位移,double 外延) {
        var 扫过=盒.expandTowards(位移).inflate(外延);
        if(!形.范围(中心).intersects(扫过)) return 经过.未接触;
        ArrayList<区间> 段=null;
        for(var 球:形.各球()) {
            var 点=中心.add(球.偏移());
            if(!球.相交(点,扫过)) continue;
            double 竖=球.半径()+外延;
            double 比=竖/(球.横径()+外延);
            var 参照=盒.move(点.reverse());
            if(比!=1) 参照=new AABB(参照.minX*比,参照.minY,参照.minZ*比,参照.maxX*比,参照.maxY,参照.maxZ*比);
            var 终=位移.reverse().multiply(比,1,比);
            double 入=new 球体扫掠(Vec3.ZERO,终,竖).首次接触(参照);
            if(入>=1) continue;
            double 出=1-new 球体扫掠(终,Vec3.ZERO,竖).首次接触(参照);
            if(出<=入) continue;
            if(入==0 && 出==1) return 经过.全程;
            if(段==null) 段=new ArrayList<>();
            段.add(new 区间(入,出));
        }
        if(段==null) return 经过.未接触;
        段.sort(Comparator.comparingDouble(区间::从));
        double 到=0,时间=0;
        for(var 区:段) {
            时间+=Math.max(0,区.至-Math.max(到,区.从));
            到=Math.max(到,区.至);
        }
        return new 经过(段.getFirst().从,Math.min(1,时间));
    }
}
