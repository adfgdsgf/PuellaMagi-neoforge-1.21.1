package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.Vec3;

/** 单端摆动。驱动只改变切向动量，约束只在有效摆长用尽时提供向心力。 */
public record 绳摆(Vec3 切向增速, double 切向力, double 径向修正, double 向心负荷) {
    public static final 绳摆 静止 = new 绳摆(Vec3.ZERO,0,0,0);

    /** 多支点之间不能绕单一支点旋转。把手势映射到水平面，以有限冲量追随手速。
     * 停手时抵住支线的合力，超出可用推力就会滑脱。松手时调用方撤去驱动。 */
    public static Vec3 平面牵拉(Vec3 input, Vec3 forward, Vec3 predicted, double response,
                                double impulse, double limit) {
        if (response <= 0) return Vec3.ZERO;
        var front = new Vec3(forward.x,0,forward.z).normalize();
        var right = new Vec3(-front.z,0,front.x);
        var desired = right.scale(input.x).add(front.scale(input.y)).scale(limit);
        var error = desired.subtract(predicted);
        double available = impulse * response;
        return error.lengthSqr() <= available*available ? error : error.normalize().scale(available);
    }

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

    /** 均匀摆臂关于末支点的转动惯量为 μL³/3，折算到线头的附加切向质量为 μL/3。 */
    public static double 切向逆质量(double inverseMass, double radius, double density) {
        return inverseMass / (1 + inverseMass * density * radius / 3);
    }

    /** 用手势的角行程推导末跨的切向速度。只能沿施力方向补足差额，不吸收已有的同向惯性。 */
    public static Vec3 随手施力(Vec3 force, double angle, double radius, Vec3 velocity, double inverseMass) {
        return 随手施力(force,angle,radius,velocity,inverseMass,0);
    }

    /** 响应只抵消沿操作轴阻碍运动的动量。新增动能仍由输入提供，制动冲量计入丝线负荷。 */
    public static Vec3 随手施力(Vec3 force, double angle, double radius, Vec3 velocity,
                              double inverseMass, double response) {
        if (inverseMass <= 0 || force.lengthSqr() == 0) return force;
        var direction = force.normalize();
        double along = velocity.dot(direction);
        double budget = force.length() - Math.min(0,along) * response / inverseMass;
        if (angle == 0) return direction.scale(budget);
        double desired = radius * Math.sin(Math.min(angle, Math.PI / 2));
        return direction.scale(Math.clamp((desired - along) / inverseMass, 0, budget));
    }

    public static 绳摆 求解(受载路径 path, double rest, Vec3 velocity, double inverseMass,
                           Vec3 force, double speedLimit) {
        return 求解(path,rest,velocity,inverseMass,force,speedLimit,0);
    }

    public static 绳摆 求解(受载路径 path, double rest, Vec3 velocity, double inverseMass,
                           Vec3 force, double speedLimit, double density) {
        if (inverseMass <= 0) return new 绳摆(Vec3.ZERO,force.length(),0,0);
        var pivot = path.点(path.支点().size());
        var arm = path.终点().subtract(pivot);
        double radius = arm.length();
        if (radius < 1e-6) return 静止;
        var axis = arm.scale(1/radius);
        double outward = velocity.dot(axis);
        var tangent = velocity.subtract(axis.scale(outward));

        double response = 切向逆质量(inverseMass,radius,density);
        var next = tangent.add(force.scale(response));
        double bound = Math.max(speedLimit,tangent.length());
        if (next.lengthSqr() > bound*bound) next = next.normalize().scale(bound);
        var delta = next.subtract(tangent);
        double transverse = delta.length()/response;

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
