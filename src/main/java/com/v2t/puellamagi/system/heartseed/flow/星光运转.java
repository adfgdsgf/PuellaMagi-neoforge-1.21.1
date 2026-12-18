package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.system.interaction.牵动规则;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.魔力感知器;
import com.v2t.puellamagi.system.magic.魔力场;
import com.v2t.puellamagi.system.magic.维持体;
import com.v2t.puellamagi.api.access.I玩家位移;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.world.交互工具;
import com.v2t.puellamagi.foundation.world.实体动力;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

import java.util.Comparator;
import java.util.List;

/** 每次施放锁定一份星路。读同一刻的环境后再施力，接触和惯性由下一刻读取。 */
public final class 星光运转 extends 维持体 {
    private static final double 恢复系数 = .45;
    private static final double 作用半径 = 2.5, 最远 = 交互工具.准星距离;
    private static final double 单位冲量 = .075, 最大冲量 = .24, 速度上限 = 1.4;
    private 星路 路;
    private 星路运行 运行;
    private final Vec3 初向, 原点;
    private long 时刻;

    private 星光运转(ServerPlayer 玩家, 星路 路) {
        super(玩家, 星光.结构, 起点(玩家), 恢复系数);
        换路(路);
        初向 = 玩家.getLookAngle();
        原点 = 位置();
    }

    public static 星光运转 启动(ServerPlayer 玩家, 星路 路) {
        var 星 = new 星光运转(玩家, 路);
        星.移动后(星.位置(), 星.位置());
        魔力场.加入(星);
        return 星;
    }

    private static Vec3 起点(ServerPlayer 玩家) {
        var 眼 = 玩家.getEyePosition();
        var 轨迹 = new 球体扫掠(眼, 眼.add(玩家.getLookAngle().scale(1.5)), 星光.结构.截面().半径());
        var 地形 = new 方块碰撞(玩家);
        if (!地形.已加载(轨迹.范围())) return 眼;
        var 首碰 = 轨迹.扫过(地形);
        return 首碰.命中() ? 首碰.位置().add(首碰.外法向().scale(1e-6)) : 轨迹.终点();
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

    @Override protected void 移动后(Vec3 从, Vec3 到) {
        来源().setData(模组附件.魔力显现, new 星光(从, 到, 来源().level().getGameTime()));
    }

    @Override protected boolean 供能中() {
        return 来源().getExistingData(模组附件.魔力运行).flatMap(v -> v).orElse(null) == this;
    }

    private List<Entity> 邻近(ServerPlayer 玩家) {
        if (!路.需要(星纹.近物) && !路.需要(星纹.拂物)) return List.of();
        var 位置 = 位置();
        var 范围 = new AABB(位置, 位置).inflate(作用半径);
        return 玩家.level().getEntities(玩家, 范围, e -> 牵动规则.可牵动(玩家, e)
                && e.getBoundingBox().distanceToSqr(位置) <= 作用半径 * 作用半径
                && 遮挡(玩家, 位置, e.getBoundingBox().getCenter()).getType() == HitResult.Type.MISS);
    }

    public boolean 推进(ServerPlayer 玩家) {
        var 位置 = 位置();
        if (!有效(玩家.serverLevel()) || 玩家.getEyePosition().distanceToSqr(位置) > 最远 * 最远
                || !玩家.level().hasChunkAt(BlockPos.containing(位置))) return false;
        var 周围 = 邻近(玩家);
        var 近物 = 路.需要(星纹.近物) ? 周围.stream().map(e -> e.getBoundingBox().getCenter().subtract(位置))
                .min(Comparator.comparingDouble(Vec3::lengthSqr)).orElse(Vec3.ZERO) : Vec3.ZERO;
        var 落点 = 路.需要(星纹.落点) ? 交互工具.准星(玩家, 最远, null).终点().subtract(位置) : Vec3.ZERO;
        var 波向 = 路.需要(星纹.波向) ? 魔力感知器.采样(玩家, 位置, false).合向() : Vec3.ZERO;
        var 环境 = new 星纹.景象(玩家.getLookAngle(), 初向, 玩家.getEyePosition().subtract(位置),
                原点.subtract(位置), 落点, 速度(), I玩家位移.读取(玩家), 近物, 波向, 时刻++, 玩家.isShiftKeyDown(), 触壁());
        var 合力 = 运行.推演(环境).分配(单位冲量, 最大冲量);
        推动(玩家, 玩家, 合力.推身());
        if (!周围.isEmpty() && 合力.拂物().lengthSqr() > 0) {
            var 每份 = 合力.拂物().scale(1d / 周围.size());
            for (var 目标 : 周围) 推动(玩家, 目标, 每份);
        }
        驱动(限速(速度().scale(.9).add(合力.移星())));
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

    private static Vec3 限速(Vec3 值) {
        if (值.lengthSqr() < 1e-8) return Vec3.ZERO;
        return 值.length() > 速度上限 ? 值.normalize().scale(速度上限) : 值;
    }
}
