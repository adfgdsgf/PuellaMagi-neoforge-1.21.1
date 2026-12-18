package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.api.access.I玩家位移;
import com.v2t.puellamagi.api.restriction.限制类型;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.physics.坠落制动;
import com.v2t.puellamagi.foundation.physics.速度修正;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.system.ability.time.epitaph.预知状态管理;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.restriction.行动限制管理器;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/** 飞行的瞬时运用。落地要降到安全速度，受击时则尽可能保持原来的运动。 */
public final class 魔力受身 {
    private 魔力受身() {}

    private static boolean 可用(ServerPlayer 玩家) {
        return 玩家.isAlive() && !玩家.isSpectator() && !玩家.isPassenger()
                && 玩家能力.是否已变身(玩家) && !行动限制管理器.是否被限制(玩家, 限制类型.释放技能)
                && !预知状态管理.是否复刻中(玩家.getUUID())
                && 技能管理器.获取可用技能(玩家).contains(基础技能.飞行.获取ID()) && 魔力身.有魔力(玩家);
    }

    public static void 落地(ServerPlayer 玩家, 坠落制动 制动, DoubleConsumer 结算) {
        if (!可用(玩家)) return;
        调动(玩家, 制动.速度需求(玩家.getGravity()), Double.POSITIVE_INFINITY,
                比例 -> 结算.accept(制动.剩余落差(比例)));
    }

    public static void 受击(ServerPlayer 玩家, Vec3 受击后, Consumer<Vec3> 施加) {
        // 持续飞行时操纵器已经用预留推力追随输入，不能在受击时再算一次。
        if (玩家.getAbilities().flying || !可用(玩家)) return;
        var 位移 = I玩家位移.读取(玩家);
        var 原速 = 玩家.getDeltaMovement();
        var 行进 = 位移.horizontalDistanceSqr() > 0 ? 位移 : 原速;
        // 已有的竖向运动不参与水平借力，避免把跳跃或自由落体算成需要抵消的击退。
        double 竖向 = 玩家.onGround() ? Math.max(0, 原速.y) : 原速.y;
        var 调整 = 速度修正.顺势(受击后.add(0, -竖向, 0), new Vec3(行进.x, 0, 行进.z));
        调动(玩家, 调整, 飞行供给.读取().冲量(), 比例 -> 施加.accept(调整.按比例(比例).add(0, 竖向, 0)));
    }

    /** 只为这一次调整实际能施加的冲量付费。出力和余额进一步限制生效比例。 */
    private static void 调动(ServerPlayer 玩家, 速度修正 调整, double 可用冲量, DoubleConsumer 生效) {
        double 需求 = 调整.所需冲量(实体动力.质量(玩家));
        double 冲量 = Math.min(需求, 可用冲量);
        double 出力 = 冲量 / 心之种配置.单位推力.get();
        if (!(出力 > 0 && Double.isFinite(出力) && Double.isFinite(需求))) return;
        float 余额 = 资源管理器.是否豁免资源消耗(玩家, 魔力值.ID)
                ? Float.POSITIVE_INFINITY : 资源管理器.获取当前值(玩家, 魔力值.ID);
        var 飞行 = 基础技能.飞行;
        var 方案 = 飞行.脉冲(玩家, 出力, 1, 余额, 比例 -> 生效.accept(比例 * (冲量 / 需求)));
        技能管理器.结算瞬发(玩家, 飞行, 方案);
    }
}
