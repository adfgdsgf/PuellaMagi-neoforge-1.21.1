package com.v2t.puellamagi.foundation.physics;

import com.v2t.puellamagi.foundation.geometry.接触面;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ContactTest {
    private final 接触面 face = new 接触面(Vec3.ZERO, new Vec3(0, 0, 2));
    private final 弹性约束 spring = new 弹性约束(.2, .3, .8);

    @Test public void 以箱体前缘求接触时刻且穿过中心后不换侧() {
        var box = AABB.ofSize(new Vec3(0, 0, .25), 1, 2, 1);
        assertEquals(.75, face.压入(box), 1e-6);
        assertEquals(.25, face.进入时刻(box, new Vec3(0, 0, 1)), 1e-6);
        assertFalse(Double.isFinite(face.进入时刻(box, new Vec3(2, 0, 0))));
        assertFalse(Double.isFinite(face.进入时刻(box, new Vec3(0, 0, -1))));
    }

    @Test public void 松弛静止支撑与快速分离都不凭空施力() {
        assertEquals(0, spring.拉力(-1, 1), 0);
        assertEquals(0, spring.冲量(1, 0), 0);
        assertEquals(0, spring.拉力(.1, -1), 0);
        assertEquals(.8, spring.冲量(50, 1), 0);
        assertEquals(0, spring.增速(.8, 1, 1), 0);
        assertEquals(.1, spring.增速(.8, 1, .7), 1e-6);
    }
}
