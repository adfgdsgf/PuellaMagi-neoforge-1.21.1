package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.foundation.energy.脉冲干涉;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.magic.魔力结构;
import com.v2t.puellamagi.foundation.physics.接触运动;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 供能者每刻提交运动，世界统一解算。持续存在、是否移动和接触后的剩余份量互相独立。 */
public abstract class 维持体 implements 魔力场.载体 {
    private final ServerPlayer 主人;
    private final ResourceKey<Level> 维度;
    private final double 恢复系数;
    private final 方块碰撞 地形;
    private 魔力结构 结构;
    private Vec3 前刻, 位置, 速度 = Vec3.ZERO;
    private double 时间;
    private boolean 触壁, 逸散;

    protected 维持体(ServerPlayer 主人, 魔力结构 结构, Vec3 起点, double 恢复系数) {
        this.主人 = 主人;
        this.结构 = 结构;
        this.恢复系数 = 恢复系数;
        维度 = 主人.level().dimension();
        地形 = new 方块碰撞(主人);
        前刻 = 位置 = 起点;
    }

    protected abstract boolean 供能中();
    protected abstract void 移动后(Vec3 从, Vec3 到);

    protected final void 驱动(Vec3 新速) {
        速度 = 新速;
        触壁 = false;
        时间 = 1;
    }

    protected final boolean 触壁() { return 触壁; }
    @Override public final ServerPlayer 来源() { return 主人; }
    @Override public final 魔力结构 结构() { return 结构; }
    @Override public final Vec3 位置() { return 位置; }
    @Override public final Vec3 速度() { return 速度; }
    @Override public final double 余时() { return 时间; }
    @Override public final boolean 就绪(long 时刻) { return 时间 > 0; }
    @Override public final boolean 有效(ServerLevel 当前) {
        return !逸散 && 维度 == 当前.dimension() && !主人.isRemoved() && 主人.level() == 当前 && 供能中();
    }

    @Override public final void 前进(double 时长) {
        时间 = Math.max(0, 时间 - 时长);
        if (速度.lengthSqr() == 0) return;
        var 路径 = new 球体扫掠(位置, 位置.add(速度.scale(时长)), 截面().半径());
        if (!地形.已加载(路径.范围())) {
            速度 = Vec3.ZERO;
            return;
        }
        var 碰 = 路径.扫过(地形);
        if (!碰.命中()) {
            位置 = 路径.终点();
            return;
        }
        触壁 = true;
        var 法向 = 碰.外法向();
        位置 = 碰.位置().add(法向.scale(1e-6));
        速度 = 接触运动.计算(速度, Vec3.ZERO, 法向).离面速度(法向, 恢复系数);
        时间 = 0;
    }

    @Override public final void 干涉后(脉冲干涉.响应 变化) {
        if (变化.消散()) {
            逸散 = true;
            时间 = 0;
            return;
        }
        速度 = 变化.速度();
        if (变化.保留比例() < 1)
            结构 = new 魔力结构(截面().保留(变化.保留比例()), 结构.维持比例());
    }

    @Override public final void 步后() {
        if (!前刻.equals(位置)) 移动后(前刻, 位置);
        前刻 = 位置;
    }
}
