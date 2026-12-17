package com.v2t.puellamagi.client.transformation;

import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.system.transformation.变身演出;
import org.junit.Test;

import static org.junit.Assert.*;

public class FadeTest {
    @Test public void 消散从当前换装高度单向退去() {
        for (float start:new float[]{12,角色骨架.STAGE+2}) {
            var effect=new 解除余光(变身演出.内置,0,start);
            assertEquals(start,effect.height(0),.001);
            float previous=start;
            for(int i=1;i<=解除余光.DURATION;i++) {
                float cut=effect.height((float)i/解除余光.DURATION);
                assertTrue(cut<=previous);
                previous=cut;
            }
            assertTrue(previous<0);
        }
    }
}
