package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public class GroundSupportTest {
    @Test public void 地面只抵消有限水平分量() {
        var force = new Vec3(.12, 0, .16);
        var onStone = 地面支撑.分担(force, .08, .6, 4);
        var onIce = 地面支撑.分担(force, .08, .98, 4);
        assertEquals(.072, onStone.horizontalDistance(), 1e-8);
        assertEquals(.1936, onIce.horizontalDistance(), 1e-8);
        assertEquals(0, onStone.cross(force).length(), 1e-8);
        assertEquals(0, 地面支撑.分担(force.scale(.25), .08, .6, 4).length(), 0);
        assertEquals(force, 地面支撑.分担(force, .08, .6, 0));
    }

    @Test public void 上提会卸掉支撑且不改变竖直速度() {
        for (double y : new double[]{-.02, 0, .04, .08, .24}) {
            var force = new Vec3(.5, y, .25);
            var adjusted = 地面支撑.分担(force, .08, .6, 4);
            assertEquals(y, adjusted.y, 0);
            if (y >= .08) assertEquals(force, adjusted);
        }
    }
}
