package com.v2t.puellamagi.client.heartseed;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public class WristContactTest {
    @Test public void 各方向绕出腕部外侧且镜像对称() {
        var wrist = new 掌部接触(1.5,2);
        for (int i=0;i<360;i++) {
            double angle = Math.toRadians(i);
            var end = new Vec3(Math.cos(angle)*12,-9,Math.sin(angle)*12);
            var point = wrist.截面(wrist.引出角(end),wrist.腕位(),0);
            assertTrue(Math.abs(point.x)>1.5 || Math.abs(point.z)>2);
            var opposite = wrist.截面(wrist.引出角(end.reverse()),wrist.腕位(),0);
            assertEquals(-point.x,opposite.x,1e-6);
            assertEquals(-point.z,opposite.z,1e-6);
            for (double t=0;t<1;t+=.05) {
                var along = point.lerp(end,t);
                assertTrue(Math.abs(along.x)>1.5 || Math.abs(along.z)>2);
            }
        }
    }
}
