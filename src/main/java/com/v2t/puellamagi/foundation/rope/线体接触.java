package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.接触切入;
import com.v2t.puellamagi.foundation.physics.接触运动;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 一段接触弧的瞬时响应。正法向表示目标压向线，正滑速表示目标相对材料滑向线头。
 * 速度单位为格/刻。法向力是张力在接触处的合力，独立于质量和游戏施力限速。
 */
public record 线体接触(受载路径.受力点 点, Vec3 位置, 接触运动 运动, double 法向力, Vec3 增速) {
    /** 载荷不能超过线能承受的张力，冲量只取实际施加给本接触的部分，含提前断裂和错时碰撞。 */
    public 接触切入 切入(绳材 rope,double resistance,double inverseMass) {
        if (inverseMass<=0) return 接触切入.无;
        double force = Math.min(法向力,rope.截面().极限拉力()*点.伸长率());
        double impulse = -增速.dot(点.方向())/inverseMass;
        return 接触切入.计算(2*rope.半径(),resistance,force,运动.法向速度(),impulse,1/inverseMass);
    }

    public double 沿线速度() { return 运动.切向速度().dot(点.切向()); }

    /** 仅在有承载时创建。沿线共享同一条弧长刻度和各支撑点的瞬时速度。 */
    static final class 采样 {
        private final 弧长路径 路径;
        private final Vec3[] 速度;

        采样(张力.端 a, 张力.端 b, List<Vec3> pivots, List<张力.侧压> loads) {
            var points = new ArrayList<Vec3>(pivots.size()+2);
            points.add(a.位置());
            points.addAll(pivots);
            points.add(b.位置());
            路径 = new 弧长路径(points);
            速度 = new Vec3[points.size()];
            java.util.Arrays.fill(速度,Vec3.ZERO);
            java.util.Arrays.fill(速度,0,1+a.随体段数(),a.速度());
            java.util.Arrays.fill(速度,速度.length-1-b.随体段数(),速度.length,b.速度());
            for (var load : loads)
                java.util.Arrays.fill(速度,load.点().首点(),load.点().末点()+1,load.速度());
        }

        Vec3 位置(受载路径.受力点 point) { return 路径.位置(point.中心里程()); }

        /** 相邻支撑的运动决定未受本目标挤压时的扫速。两端之间的地形支点保持静止。 */
        private Vec3 扫速(受载路径.受力点 point) {
            int left = point.首点()-1, right = point.末点()+1;
            double length = 路径.里程(right)-路径.里程(left);
            double t = (point.中心里程()-路径.里程(left))/length;
            return 速度[left].lerp(速度[right],t);
        }

        double 法向速度(张力.侧压 load) {
            return load.速度().subtract(扫速(load.点())).dot(load.点().方向());
        }

        /** 从起端收放，按均匀应变分摊总伸长。支点改变走向，沿线材料仍可穿过。 */
        接触运动 运动(张力.侧压 load, double prefixRate, double geometryRate, double reelSpeed) {
            var point = load.点();
            double fraction = point.中心里程()/路径.长度();
            double slip = prefixRate + load.速度().dot(point.入向()) - fraction*geometryRate
                    + (1-fraction)*reelSpeed;
            var sweep = 扫速(point);
            var tangent = point.切向();
            double flow = load.速度().subtract(sweep).dot(tangent)-slip;
            return 接触运动.计算(load.速度(),sweep.add(tangent.scale(flow)),point.方向());
        }
    }
}
