package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.animation.操作手位;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

/** 持物变化只影响表现。双手持物时，线头悬在惯用手一侧。 */
record 丝线手位(HumanoidArm 引线侧, boolean 悬浮) {
    static 丝线手位 读取(Player player) {
        return 选择(player.getMainArm(), player.getMainHandItem().isEmpty(), player.getOffhandItem().isEmpty());
    }

    static 丝线手位 选择(HumanoidArm main, boolean mainEmpty, boolean offEmpty) {
        return new 丝线手位(操作手位.优先空手(main, mainEmpty, offEmpty), !mainEmpty && !offEmpty);
    }

    int 方向() { return 引线侧 == HumanoidArm.RIGHT ? 1 : -1; }
}
