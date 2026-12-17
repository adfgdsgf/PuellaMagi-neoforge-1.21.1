package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.ArrayList;
import static org.junit.Assert.*;

public class MovementSweepTest {
    @Test public void 高速行程在起终点都超出局部范围时仍可被找到() {
        var trace = new 位移扫掠();
        var start = new Vec3(0,0,-10);
        var end = new Vec3(0,0,10);
        var box = AABB.ofSize(start,1,2,1);
        var motion = end.subtract(start);
        trace.登记(5,1,start,box,motion);
        var ids = new ArrayList<Integer>();
        var area = AABB.ofSize(Vec3.ZERO,4,4,4);
        trace.查询(5,area,ids::add);
        assertEquals(java.util.List.of(1),ids);
        assertEquals(motion,trace.位移(5,1,end));
        assertEquals(Vec3.ZERO,trace.位移(5,1,end.add(0,0,3)));
        assertEquals(Vec3.ZERO,trace.位移(6,1,end));
        ids.clear();
        trace.查询(6,area,ids::add);
        assertTrue(ids.isEmpty());
    }
}
