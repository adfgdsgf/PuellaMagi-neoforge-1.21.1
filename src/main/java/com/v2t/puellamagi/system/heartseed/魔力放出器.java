package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.system.magic.魔力场;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.魔力弹事件包;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.HumanoidArm;
import java.util.List;

/** 放出决定如何凝聚与支付，离手后的运动交给世界魔力场。 */
public final class 魔力放出器 {
    private 魔力放出器() {}

    // 同一服务端线程分配。即使队列销毁重建，也不复用仍在客户端散逸的编号。
    private static int 序号;

    public static boolean 正在凝聚(ServerPlayer 玩家) {
        var 世界 = 玩家.serverLevel();
        return 魔力场.存在(世界, 体 -> 体 instanceof 魔力弹 弹 && 弹.正在凝聚(玩家, 世界.getGameTime()));
    }

    public static void 放出(ServerPlayer 玩家, double 投入) {
        放出(玩家, 投入, List.of(new 魔力弹道.分支(玩家.getLookAngle(), 1)));
    }

    static void 放出(ServerPlayer 玩家, double 投入, List<魔力弹道.分支> 各支) {
        var 世界 = 玩家.serverLevel();
        var 轨迹组 = 魔力弹道.布置(玩家.getEyePosition(), 心之种配置.射程.get(), 心之种配置.弹速.get(),
                投入, 玩家.getMainArm() == HumanoidArm.LEFT, 各支);
        for (var 轨迹 : 轨迹组) {
            int 编号 = ++序号;
            魔力场.加入(new 魔力弹(编号, 玩家, 轨迹, 心之种配置.威力.get()));
            网络工具.发送给追踪者和自己(玩家, 魔力弹事件包.起始(编号, 轨迹,魔力底色.读取(玩家)));
        }
        世界.playSound(null, 玩家.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .55f, 1.65f);
    }
}
