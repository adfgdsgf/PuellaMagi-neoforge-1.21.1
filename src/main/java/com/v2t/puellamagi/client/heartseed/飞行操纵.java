package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.飞行调配;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

public final class 飞行操纵 {
    private 飞行操纵() {}

    public static boolean 接管(LocalPlayer 玩家) {
        return 玩家.hasData(模组附件.飞行动力) && 玩家.getAbilities().flying
                && 玩家.isAlive() && !玩家.isSpectator() && !玩家.isPassenger()
                && 玩家 == Minecraft.getInstance().getCameraEntity()
                && !客户端复刻管理器.本体是否纯帧回放中(玩家.getUUID());
    }

    private static int 升降(Input 输入) {
        return (输入.jumping ? 1 : 0) - (输入.shiftKeyDown ? 1 : 0);
    }

    /** 让原版疾跑判定读取三维移动输入。只看意图，不让惯性或外力维持疾跑。 */
    public static float 输入幅度(Input 输入) {
        int 竖向 = 升降(输入);
        return (float)Math.sqrt(输入.leftImpulse * 输入.leftImpulse + 输入.forwardImpulse * 输入.forwardImpulse + 竖向 * 竖向);
    }

    /** 原版拥有疾跑状态，方块裁剪仍交给 Entity.move。 */
    public static void 移动(LocalPlayer 玩家, Vec3 输入) {
        var 方向 = new Vec3(输入.x, 升降(玩家.input), 输入.z).yRot((float)-Math.toRadians(玩家.getYRot()));
        var 动力 = 玩家.getData(模组附件.飞行动力).分配(玩家.isSprinting(), 飞行调配.读取(玩家));
        var 速度 = 动力.推进(玩家.getDeltaMovement(), 方向, 实体动力.质量(玩家), 玩家.getGravity());
        玩家.setDeltaMovement(速度);
        玩家.move(MoverType.SELF, 速度);
        玩家.resetFallDistance();
        玩家.calculateEntityAnimation(false);
    }
}
