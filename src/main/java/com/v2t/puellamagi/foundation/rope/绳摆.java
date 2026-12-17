package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.Vec3;

/** 单端摆动。驱动只改变切向动量，约束只在有效摆长用尽时提供向心力。 */
public record 绳摆(Vec3 切向增速, double 切向力, double 径向修正, double 向心负荷) {
    public static final 绳摆 静止 = new 绳摆(Vec3.ZERO,0,0,0);

    /** 起摆时从玩家视角确定正向。外置支点可能在目标后方，正向必须整次保持。 */
    public static double 起摆朝向(受载路径 path, Vec3 right) {
        return 环向输入(path,1,0,right).dot(right) < 0 ? -1 : 1;
    }

    /** 横向输入表示绕竖轴的转向。越过侧面或背面时，世界中的施力方向随摆臂连续旋转。 */
    public static Vec3 环向输入(受载路径 path, double horizontal, double vertical, Vec3 right) {
        var radius = path.终点().subtract(path.点(path.支点().size())).normalize();
        var tangent = new Vec3(-radius.z,0,radius.x).normalize();
        if (tangent.lengthSqr() == 0) tangent = right;
        var up = tangent.cross(radius).normalize();
        return tangent.scale(horizontal).add(up.scale(vertical));
    }

    public static Vec3 切向驱动(受载路径 path, Vec3 input, double friction) {
        double amount = input.length();
        if (amount == 0) return Vec3.ZERO;
        var arm = path.终点().subtract(path.点(path.支点().size())).normalize();
        var tangent = input.subtract(arm.scale(input.dot(arm)));
        return tangent.scale(绕线传动.有效行程(path,input,friction)/amount);
    }

    public static 绳摆 求解(受载路径 path, double rest, Vec3 velocity, double inverseMass,
                           Vec3 force, double speedLimit) {
        if (inverseMass <= 0) return new 绳摆(Vec3.ZERO,force.length(),0,0);
        var pivot = path.点(path.支点().size());
        var arm = path.终点().subtract(pivot);
        double radius = arm.length();
        if (radius < 1e-6) return 静止;
        var axis = arm.scale(1/radius);
        double outward = velocity.dot(axis);
        var tangent = velocity.subtract(axis.scale(outward));

        var next = tangent.add(force.scale(inverseMass));
        double bound = Math.max(speedLimit,tangent.length());
        if (next.lengthSqr() > bound*bound) next = next.normalize().scale(bound);
        var delta = next.subtract(tangent);
        double transverse = delta.length()/inverseMass;

        // 前面的跨段已占去一部分线长。额外伸长仍由原有弹性约束负责，不能重复校正。
        double length = 绕线路径.长度(path.起点(),path.终点(),path.支点());
        double available = radius + Math.max(0,rest-length);
        double lateral2 = next.lengthSqr();
        double along = radius + outward;
        if (along <= 0 || along*along + lateral2 <= available*available)
            return new 绳摆(delta,transverse,0,0);

        // 只抵消下一刻将超出摆长的径向位移。断裂按限速前所需的向心力判定。
        double correction = along - Math.sqrt(Math.max(0,available*available-lateral2));
        return new 绳摆(delta,transverse,correction/inverseMass,lateral2/(available*inverseMass));
    }
}
