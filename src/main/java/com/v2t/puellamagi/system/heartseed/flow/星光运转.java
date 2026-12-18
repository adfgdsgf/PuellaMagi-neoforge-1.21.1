package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.system.interaction.牵动规则;
import com.v2t.puellamagi.api.access.I玩家位移;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.world.交互工具;
import com.v2t.puellamagi.foundation.world.实体动力;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

import java.util.Comparator;
import java.util.List;

/** 每次施放锁定一份星路。读同一刻的环境后再施力，接触和惯性由下一刻读取。 */
public final class 星光运转 {
    private static final double 作用半径 = 2.5, 最远 = 交互工具.准星距离;
    private static final double 单位冲量 = .075, 最大冲量 = .24, 速度上限 = 1.4;
    private final ResourceKey<Level> 维度;
    private 星路 路;
    private 星路运行 运行;
    private final Vec3 初向, 原点;
    private Vec3 位置, 速度 = Vec3.ZERO;
    private long 时刻;
    private boolean 触壁;

    public 星光运转(ServerPlayer 玩家, 星路 路) {
        换路(路);
        维度 = 玩家.level().dimension();
        初向 = 玩家.getLookAngle();
        var 眼 = 玩家.getEyePosition();
        var 界 = 遮挡(玩家, 眼, 眼.add(初向.scale(1.6)));
        位置 = 原点 = 眼.add(初向.scale(Math.max(0, 眼.distanceTo(界.getLocation()) - .1)));
        同步(玩家, 位置);
    }

    public void 换路(星路 新路) {
        路 = 新路;
        运行 = 新路.启动();
    }

    public boolean 重按() {
        if (!路.需要(星纹.按住) && !路.需要(星纹.切换)) return false;
        运行.按下();
        return true;
    }

    public void 松开() { 运行.松开(); }

    private static BlockHitResult 遮挡(ServerPlayer 玩家, Vec3 从, Vec3 到) {
        return 玩家.level().clip(new ClipContext(从, 到, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, 玩家));
    }

    private void 同步(ServerPlayer 玩家, Vec3 从) {
        玩家.setData(模组附件.魔力显现, new 星光(从, 位置, 玩家.level().getGameTime()));
    }

    private List<Entity> 邻近(ServerPlayer 玩家) {
        if (!路.需要(星纹.近物) && !路.需要(星纹.拂物)) return List.of();
        var 范围 = new AABB(位置, 位置).inflate(作用半径);
        return 玩家.level().getEntities(玩家, 范围, e -> 牵动规则.可牵动(玩家, e)
                && e.getBoundingBox().distanceToSqr(位置) <= 作用半径 * 作用半径
                && 遮挡(玩家, 位置, e.getBoundingBox().getCenter()).getType() == HitResult.Type.MISS);
    }

    public boolean 推进(ServerPlayer 玩家) {
        if (维度 != 玩家.level().dimension() || 玩家.getEyePosition().distanceToSqr(位置) > 最远 * 最远
                || !玩家.level().hasChunkAt(BlockPos.containing(位置))) return false;
        var 周围 = 邻近(玩家);
        var 近物 = 路.需要(星纹.近物) ? 周围.stream().map(e -> e.getBoundingBox().getCenter().subtract(位置))
                .min(Comparator.comparingDouble(Vec3::lengthSqr)).orElse(Vec3.ZERO) : Vec3.ZERO;
        var 落点 = 路.需要(星纹.落点) ? 交互工具.准星(玩家, 最远, null).终点().subtract(位置) : Vec3.ZERO;
        var 环境 = new 星纹.景象(玩家.getLookAngle(), 初向, 玩家.getEyePosition().subtract(位置),
                原点.subtract(位置), 落点, 速度, I玩家位移.读取(玩家), 近物, 时刻++, 玩家.isShiftKeyDown(), 触壁);
        var 合力 = 运行.推演(环境).分配(单位冲量, 最大冲量);
        推动(玩家, 玩家, 合力.推身());
        if (!周围.isEmpty() && 合力.拂物().lengthSqr() > 0) {
            var 每份 = 合力.拂物().scale(1d / 周围.size());
            for (var 目标 : 周围) 推动(玩家, 目标, 每份);
        }
        移动(玩家, 合力.移星());
        return 运行.仍在运行();
    }

    private static void 推动(ServerPlayer 玩家, Entity 目标, Vec3 冲量) {
        if (冲量.lengthSqr() == 0) return;
        var 方向 = 冲量.normalize();
        double 余量 = 速度上限 - 方向.dot(目标 instanceof ServerPlayer 人 ? I玩家位移.读取(人) : 目标.getDeltaMovement());
        if (余量 <= 0) return;
        double 增速 = Math.min(余量, 冲量.length() * 实体动力.逆质量(目标));
        实体动力.施加增速(玩家, 目标, 方向.scale(增速), () -> false);
    }

    private void 移动(ServerPlayer 玩家, Vec3 冲量) {
        速度 = 速度.scale(.9).add(冲量);
        触壁 = false;
        if (速度.lengthSqr() < 1e-8) {
            速度 = Vec3.ZERO;
            return;
        }
        if (速度.length() > 速度上限) 速度 = 速度.normalize().scale(速度上限);
        var 从 = 位置;
        var 到 = 从.add(速度);
        if (!玩家.level().hasChunkAt(BlockPos.containing(到))) {
            速度 = Vec3.ZERO;
            return;
        }
        var 界 = 遮挡(玩家, 从, 到);
        触壁 = 界.getType() == HitResult.Type.BLOCK;
        if (触壁) {
            var 法向 = Vec3.atLowerCornerOf(界.getDirection().getNormal());
            到 = 界.getLocation().add(法向.scale(.02));
            速度 = 速度.subtract(法向.scale(1.45 * 速度.dot(法向)));
        }
        位置 = 到;
        同步(玩家, 从);
    }
}
