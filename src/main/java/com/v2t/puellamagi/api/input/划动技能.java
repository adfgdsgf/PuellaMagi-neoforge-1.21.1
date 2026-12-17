package com.v2t.puellamagi.api.input;

import com.v2t.puellamagi.foundation.input.划动;
import com.v2t.puellamagi.api.I技能;
import net.minecraft.server.level.ServerPlayer;

/** 只在服务端已跟踪按住的技能上派发完整划动。 */
public interface 划动技能 extends I技能 {
    float 最小划幅();
    void 划动时(ServerPlayer player, 划动 gesture);
}
