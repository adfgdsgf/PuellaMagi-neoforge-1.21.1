package com.v2t.puellamagi.foundation.input;

import net.minecraft.world.phys.Vec3;

/** 按时间累计二维角位移，可按有符号纵轴或任意方向甩速读取。 */
public final class 拖动轴 {
    private final double 起步角, 满速;
    private boolean 已开始;
    private float 偏航, 俯仰;
    private double 横向;
    private double 累积, 时长;

    public 拖动轴(double start, double maxSpeed) {
        起步角 = start;
        满速 = maxSpeed;
    }

    /** 在第一帧转向之前记下本次采样的屏幕坐标系，避免甩头后再用终点朝向反推。 */
    public void 采样(指向移动 delta, float yaw, float pitch) {
        if (时长 == 0) {
            偏航 = yaw;
            俯仰 = pitch;
        }
        采样(delta);
    }

    public void 采样(指向移动 delta) {
        // 空帧已包含在取样周期里。重复累计会让按住再甩比刚按下就甩更弱。
        if (!delta.有位移()) return;
        横向 += delta.横移();
        累积 += delta.纵移();
        时长 += delta.秒();
    }

    /** 镜头接管和帧间采样共用同一角速度死区。 */
    public boolean 超过死区(指向移动 sample, double interval) {
        return interval > 0 && sample.有位移() && sample.角速度() > 起步角 / interval;
    }

    public double 每刻转角(double interval) {
        if (interval <= 0) return 0;
        double degrees = Math.hypot(横向, 累积) * interval / Math.max(时长, interval);
        return Math.min(Math.PI, Math.toRadians(degrees));
    }

    /** 屏幕右、上分别为正。轴向控制直接消费这两个分量，不受采样后镜头运动的影响。 */
    public Vec3 取平面甩速(double interval) {
        double duration = Math.max(interval, 时长);
        double x = 横向, y = 累积;
        横向 = 累积 = 时长 = 0;
        if (interval <= 0 || duration <= 0) return Vec3.ZERO;
        double rate = Math.hypot(x,y) / duration;
        double speed = Math.clamp((rate - 起步角 / interval) / 满速, 0, 1);
        if (speed == 0) return Vec3.ZERO;
        return new Vec3(x, -y, 0).normalize().scale(speed);
    }

    /** 把观察者的平移投到右/前两轴，与鼠标合并后只限制一次总行程。 */
    public static Vec3 合并平移(Vec3 gesture, Vec3 travel, float yaw, double span) {
        if (span <= 0 || travel.horizontalDistanceSqr() == 0) return gesture;
        var front = Vec3.directionFromRotation(0,yaw);
        var right = new Vec3(-front.z,0,front.x);
        var sum = gesture.add(travel.dot(right)/span,travel.dot(front)/span,0);
        return sum.lengthSqr() > 1 ? sum.normalize() : sum;
    }

    /** 世界空间控制按起手视角映射。 */
    public Vec3 取甩速(double interval) {
        var input = 取平面甩速(interval);
        var right = Vec3.directionFromRotation(0, 偏航 + 90);
        var up = Vec3.directionFromRotation(俯仰 - 90, 偏航);
        return right.scale(input.x).add(up.scale(input.y));
    }

    public float 取速度(double interval) {
        横向 = 0;
        if (!已开始 && Math.abs(累积) > 起步角) {
            已开始 = true;
            累积 -= Math.copySign(起步角, 累积);
        }
        double duration = Math.max(interval, 时长);
        时长 = 0;
        if (!已开始 || duration <= 0) return 0;
        float speed = (float) Math.clamp(累积 / duration / 满速, -1, 1);
        累积 = 0;
        return speed;
    }
}
