package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ImpactTest {
    private final Vec3 normal = new Vec3(0, 0, 1);
    private final 撞击结算 rule = new 撞击结算(.3, 24, 1, .35);

    @Test public void 相对速度只取正面撞停分量计算冲击() {
        var glance = 接触运动.计算(new Vec3(8, 2, .8), new Vec3(3, 2, .1), normal);
        var straight = 接触运动.计算(normal.scale(.7), Vec3.ZERO, normal);
        assertEquals(.7, glance.法向速度(), 1e-6);
        assertEquals(new Vec3(5, 0, 0), glance.切向速度());
        assertEquals(straight.撞停能量(1, .3), glance.撞停能量(1, .3), 1e-6);
        assertEquals(0, 接触运动.计算(normal, normal, normal).撞停能量(2, 0), 0);
        assertEquals(0, 接触运动.计算(Vec3.ZERO, normal, normal).撞停能量(2, 0), 0);
        assertEquals(0, 接触运动.计算(normal.scale(.2), Vec3.ZERO, normal).撞停能量(2, .3), 0);
    }

    @Test public void 同速硬墙伤人更多软墙更易碎() {
        var speed = 接触运动.计算(normal.scale(.7), Vec3.ZERO, normal);
        var glass = rule.求解(speed, 1, .3);
        var stone = rule.求解(speed, 1, 1.5);
        assertTrue(glass.方块损伤() > 1 && stone.方块损伤() < 1);
        assertTrue(glass.实体伤害() < stone.实体伤害());
        assertEquals(0, rule.求解(speed, 10, -1).方块损伤(), 0);
        assertEquals(1, rule.求解(speed, 1, 0).方块损伤(), 0);
        assertEquals(stone.实体伤害() * 2, rule.求解(speed, 2, 1.5).实体伤害(), 1e-6);
        assertEquals(4, speed.撞停能量(1, 0) / 接触运动.计算(normal.scale(.35), Vec3.ZERO, normal).撞停能量(1, 0), 1e-6);
    }

    @Test public void 接触摩擦精确停稳且只作用于水平面() {
        var slide = new Vec3(.3,-.2,.4);
        var ice = 地面支撑.滑动(slide,.08,.98);
        var stone = 地面支撑.滑动(slide,.08,.6);
        assertTrue(ice.horizontalDistance() > stone.horizontalDistance());
        assertEquals(.75,stone.x/stone.z,1e-8);
        for (int i=0;i<30;i++) {
            var after = 地面支撑.滑动(stone,.08,.6);
            assertEquals(-.2,after.y,0);
            assertTrue(after.x>=0 && after.z>=0 && after.horizontalDistance() <= stone.horizontalDistance());
            stone = after;
        }
        assertEquals(0,stone.horizontalDistance(),0);
    }

    @Test public void 弱拉力不能拖走静止物体且上提会减轻接触() {
        var nudge = normal.scale(.01);
        assertEquals(0,地面支撑.起滑(nudge,.04,.6).horizontalDistance(),0);
        assertEquals(nudge,地面支撑.起滑(nudge,.04,.98));
        var lift = nudge.add(0,.04,0);
        assertEquals(lift,地面支撑.起滑(lift,.04,.6));
    }

    @Test public void 自主移动不记作外力摩擦和反向会耗尽余速() {
        var impulse = 外力余速.静止.叠加(new Vec3(2, 0, .5), normal.scale(.3));
        assertEquals(.3, impulse.速度().z, 1e-6);
        assertEquals(0, impulse.速度().x, 0);
        var after = impulse.跟随(normal.scale(.2)).跟随(normal);
        assertEquals(.2, after.速度().z, 1e-6);
        assertEquals(Vec3.ZERO, after.跟随(normal.reverse()).速度());
        assertEquals(0, 外力余速.静止.叠加(normal, normal.scale(-.5)).速度().length(), 0);
    }
}
