package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.function.Predicate;

/** 同一次平移只查询一次地形，所有截面按共同时间轴选择首次接触。 */
public final class 球组扫掠<T> {
    private final Vec3 起点,终点;
    private final AABB 范围;
    private final 球体扫掠[] 路径;
    private double 时刻=Double.POSITIVE_INFINITY;
    private Vec3 法向=Vec3.ZERO;
    private T 对象;

    public 球组扫掠(球组 形,Vec3 起点,Vec3 终点) {
        this(形,起点,形,终点);
    }

    public 球组扫掠(球组 形,Vec3 起点,球组 末形,Vec3 终点) {
        this.起点=起点;
        this.终点=终点;
        范围=形.范围(起点).minmax(末形.范围(终点)).inflate(1e-8);
        路径=new 球体扫掠[形.各球().size()];
        for(int i=0;i<路径.length;i++) {
            var 球=形.各球().get(i);
            路径[i]=new 球体扫掠(起点.add(球.偏移()),终点.add(末形.各球().get(i).偏移()),球.半径());
        }
    }

    public AABB 范围() {return 范围;}
    public double 比例() {return Math.min(1,时刻);}
    public Vec3 终点() {return 终点;}
    public boolean 命中() {return Double.isFinite(时刻);}
    public Vec3 位置() {return 命中()?起点.lerp(终点,时刻):终点;}
    /** 只投影到达首次接触之后尚未走完的路段，避免重复计算已经走过的距离。 */
    public Vec3 沿面余量() {
        return !命中() || 法向.lengthSqr()==0 ? Vec3.ZERO : 滑移碰撞.沿面分量(终点.subtract(位置()),法向);
    }
    public Vec3 外法向() {return 法向;}
    public T 目标() {return 对象;}

    public void 检查(碰撞场景 场景) {场景.收集(范围,盒->检查(盒,null,n->true));}

    public void 检查(AABB 盒,T 候选,Predicate<Vec3> 接受) {
        for(var 路:路径) {
            if (!路.范围().intersects(盒)) continue;
            var 碰=路.new 最近接触<T>();
            碰.检查(盒,候选);
            if (!碰.命中() || 碰.时刻()>=时刻) continue;
            var 向=碰.外法向();
            if (向.lengthSqr()==0) 向=碰.位置().subtract(盒.getCenter()).normalize();
            if (!接受.test(向)) continue;
            对象=候选;
            法向=向;
            时刻=碰.时刻();
        }
    }
}
