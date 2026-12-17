package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 沿合冲量方向计算动能变化。主动释放只扣款，被动回摆只能回收制动时吸收的那部分功。 */
public final class 可用功 {
    private final double 回收率;
    private double 剩余;

    public 可用功(double energy) { this(energy,0); }

    private 可用功(double energy,double recovered) {
        if (energy < 0 || !Double.isFinite(energy)) throw new IllegalArgumentException("Invalid stored energy");
        剩余 = energy;
        回收率 = recovered;
    }

    /** 恢复系数是速度比，能量比为它的平方。 */
    public static 可用功 回摆(double restitution) {
        if (!(restitution >= 0 && restitution <= 1)) throw new IllegalArgumentException("Invalid restitution");
        return new 可用功(0,restitution*restitution);
    }

    /** 仅对沿冲量轴的速度做功，切向分量不变。先减速再反向时，同一次施力也要算制动损耗。 */
    public double 比例(Vec3 velocity, Vec3 delta, double inverseMass) {
        if (inverseMass <= 0) return 0;
        double square = delta.lengthSqr();
        if (square == 0) return 1;
        double projection = velocity.dot(delta);
        if (projection <= -square) return 1;
        double retained = projection < 0 ? 回收率 : 1;
        double bound = Math.sqrt(projection*projection*retained + 2*剩余*inverseMass*square);
        return Math.min(1,(bound-projection)/square);
    }

    public Vec3 取用(Vec3 velocity, Vec3 delta, double inverseMass) {
        if (inverseMass <= 0 || delta.lengthSqr() == 0) return Vec3.ZERO;
        var actual = delta.scale(比例(velocity,delta,inverseMass));
        double square = actual.lengthSqr();
        if (square == 0) return Vec3.ZERO;
        double projection = velocity.dot(actual);
        double stop = Math.clamp(-projection/square,0,1);
        double absorbed = -stop*(projection + .5*stop*square)/inverseMass;
        double net = (projection + .5*square)/inverseMass;
        剩余 = Math.max(0,剩余-net-absorbed*(1-回收率));
        return actual;
    }
}
