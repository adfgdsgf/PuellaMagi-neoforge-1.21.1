package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.飞行调配;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import net.minecraft.client.Minecraft;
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

    /** 输入沿用原版移动方向；只求速度，方块裁剪仍交给 Entity.move。 */
    public static boolean 移动(LocalPlayer 玩家, Vec3 输入, boolean 上次疾飞) {
        int 竖向 = (玩家.input.jumping ? 1 : 0) - (玩家.input.shiftKeyDown ? 1 : 0);
        var 方向 = new Vec3(输入.x, 竖向, 输入.z).yRot((float)-Math.toRadians(玩家.getYRot()));
        // 双击前进沿用原版。直接读取绑定键，横移、倒飞和垂直飞行无需原版疾跑状态。
        boolean 疾飞 = 方向.lengthSqr() == 0 ? 上次疾飞
                : 玩家.isSprinting() || Minecraft.getInstance().options.keySprint.isDown();
        var 动力 = 玩家.getData(模组附件.飞行动力).分配(疾飞, 飞行调配.读取(玩家));
        var 速度 = 动力.推进(玩家.getDeltaMovement(), 方向, 实体动力.质量(玩家), 玩家.getGravity());
        玩家.setDeltaMovement(速度);
        玩家.move(MoverType.SELF, 速度);
        玩家.resetFallDistance();
        玩家.calculateEntityAnimation(false);
        // 同时松开移动键和疾跑键时，沿用刚才那次飞行的制动方式。
        return 疾飞 && 速度.lengthSqr() > 0;
    }
}
