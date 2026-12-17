package com.v2t.puellamagi.foundation.client.render;

import net.minecraft.world.phys.Vec3;

/** 透视视锥，原点是观察者眼睛。自由区内不转向，边缘按目标体积计算后退距离。 */
public record 跟随取景(double 横斜率, double 纵斜率, double 自由区) {
    public static 跟随取景 创建(double fov, double aspect, double margin, double free) {
        double slope = Math.tan(Math.toRadians(fov / 2)) * (1 - margin);
        return new 跟随取景(slope * aspect, slope, free);
    }

    public record 转角(double 偏航, double 俯仰) {}

    public 转角 跟随(Vec3 offset, 视轴 axes, double budget, double distance) {
        double radius = offset.length();
        if (radius == 0 || budget <= 0) return new 转角(0, 0);
        double front = offset.dot(axes.前);
        double depth = front + distance;
        // 用画面上的偏移驱动转向。拉远后镜头绕玩家转，经过身后时逐渐卸掉转向，避免反打。
        double weight = distance == 0 ? 1 : Math.clamp((1 + front / radius) / 2, 0, 1);
        double x = 转向(Math.toDegrees(Math.atan2(offset.dot(axes.右), depth)), 横斜率);
        double y = 转向(Math.toDegrees(Math.atan2(-offset.dot(axes.上), depth)), 纵斜率);
        double step = budget * weight / Math.max(1, Math.hypot(x, y));
        return new 转角(x * step, y * step);
    }

    private double 转向(double angle, double slope) {
        double start = Math.toDegrees(Math.atan(slope * 自由区));
        double end = Math.toDegrees(Math.atan(slope));
        if (Math.abs(angle) <= start) return 0;
        double rate = Math.min(1, (Math.abs(angle) - start) / (end - start));
        return Math.copySign(rate * rate * (3 - 2 * rate), angle);
    }

    /** 把切向位移沿当前半径外推，最多看向下一象限。径向移动仍按直线估计。 */
    public static Vec3 预判(Vec3 offset, Vec3 travel) {
        double radius = offset.length();
        if (radius == 0) return travel;
        var axis = offset.scale(1 / radius);
        var tangent = travel.subtract(axis.scale(travel.dot(axis)));
        double angle = Math.min(Math.PI / 2, tangent.length() / radius);
        if (angle == 0) return offset.add(travel);
        return offset.scale(Math.cos(angle)).add(tangent.normalize().scale(radius * Math.sin(angle)));
    }

    public record 视轴(Vec3 前, Vec3 右, Vec3 上) {
        public 视轴(float yaw, float pitch) {
            this(Vec3.directionFromRotation(pitch, yaw), Vec3.directionFromRotation(0, yaw + 90),
                    Vec3.directionFromRotation(pitch - 90, yaw));
        }
    }

    /** 求使目标包围盒八角全部落入左右、上下四个半空间的最小轴向退距。 */
    public double 退距(视轴 axes, Vec3 center, Vec3 half) {
        double depth = center.dot(axes.前);
        return Math.max(0, Math.max(
                边界(axes.前, axes.右, center, half, 横斜率),
                边界(axes.前, axes.上, center, half, 纵斜率)) - depth);
    }

    private static double 边界(Vec3 forward, Vec3 side, Vec3 center, Vec3 half, double slope) {
        var normal = side.scale(1 / slope);
        double lateral = center.dot(normal);
        return Math.max(lateral + 支撑(normal.subtract(forward), half),
                -lateral + 支撑(normal.add(forward), half));
    }

    private static double 支撑(Vec3 axis, Vec3 half) {
        return Math.abs(axis.x) * half.x + Math.abs(axis.y) * half.y + Math.abs(axis.z) * half.z;
    }
}
