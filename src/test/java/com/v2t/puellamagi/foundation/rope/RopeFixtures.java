package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.foundation.physics.弹性碰撞;

public final class RopeFixtures {
    private RopeFixtures() {}

    public static 绳材 rope(受拉材料.截面 section,double radius) {
        return new 绳材(section,radius,.84,.04,.35,new 弹性碰撞(.75));
    }

    public static 绳材 rope(double strength) {
        return rope(new 受拉材料.截面(new 受拉材料(strength,1),1),.025);
    }
}
