package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.foundation.energy.脉冲干涉;
import com.v2t.puellamagi.foundation.physics.双体冲量;
import com.v2t.puellamagi.foundation.world.实体动力;
import net.minecraft.world.entity.Entity;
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
    private boolean 逸散;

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
    protected abstract boolean 可触及(Entity 目标);

    /** 入射物和被推动的物体使用相同的相对质量、接触法向和材料响应。 */
    final 双体冲量 接触(Vec3 来速,double 质量,Vec3 外法向) {
        return 双体冲量.交换(速度,截面().份量(),来速,质量,外法向,恢复系数);
    }

    final void 受力(Vec3 新速) {
        响应(new 脉冲干涉.响应(新速,1));
    }

    protected final void 驱动(Vec3 新速) {
        速度 = 新速;
        时间 = 1;
    }

    /** 地形、实体、投射物和其他魔力都由同一处报告外界对运动的改变。 */
    protected void 运动受扰() {}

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
        if (时长 <= 0) return;
        var 路径 = new 球体扫掠(位置, 位置.add(速度.scale(时长)), 截面().半径());
        if (!地形.已加载(路径.范围())) {
            速度 = Vec3.ZERO;
            return;
        }
        var 碰 = 路径.<Entity>扫过(地形);
        // 与地形共用最近接触。已分开的物体不再阻碍本步移动。
        for(var e:主人.serverLevel().getEntities(主人,路径.范围(),this::可触及)) {
            var 盒=e.getBoundingBox();
            var 面=路径.new 最近接触<Entity>();
            面.检查(盒,e);
            if(!面.命中()) continue;
            var 向外=面.外法向().reverse();
            if(向外.lengthSqr()==0) 向外=盒.getCenter().subtract(位置).normalize();
            if(速度.subtract(e.getDeltaMovement()).dot(向外)>0) 碰.检查(盒,e);
        }
        if (!碰.命中()) {
            位置 = 路径.终点();
            return;
        }
        时间=0;
        var 法向=碰.外法向();
        var 对方=碰.目标();
        if(对方!=null) {
            if(法向.lengthSqr()==0) 法向=位置.subtract(对方.getBoundingBox().getCenter()).normalize();
            var 原速=对方.getDeltaMovement();
            var 交换=接触(原速,实体动力.质量(对方),法向.reverse());
            位置=碰.位置();
            实体动力.施加增速(主人,对方,交换.乙速度().subtract(原速),()->可触及(对方));
            受力(交换.甲速度());
            return;
        }
        if(法向.lengthSqr()==0) {受力(Vec3.ZERO);return;}
        位置=碰.位置().add(法向.scale(1e-6));
        受力(接触运动.计算(速度,Vec3.ZERO,法向).离面速度(法向,恢复系数));
    }

    @Override public final void 干涉后(脉冲干涉.响应 变化) {
        if (变化.消散()) {
            逸散 = true;
            时间 = 0;
            return;
        }
        if (!速度.equals(变化.速度())) 运动受扰();
        速度 = 变化.速度();
        if (变化.保留比例() < 1)
            结构 = new 魔力结构(截面().保留(变化.保留比例()), 结构.维持比例());
    }

    @Override public final void 步后() {
        if (!前刻.equals(位置)) 移动后(前刻, 位置);
        前刻 = 位置;
    }
}
