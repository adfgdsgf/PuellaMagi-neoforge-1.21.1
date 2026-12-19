package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.foundation.energy.脉冲干涉;
import com.v2t.puellamagi.foundation.physics.双体冲量;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.foundation.world.移动表面;
import com.v2t.puellamagi.foundation.geometry.球组;
import net.minecraft.world.entity.Entity;
import com.v2t.puellamagi.foundation.geometry.球组扫掠;
import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import com.v2t.puellamagi.foundation.magic.魔力结构;
import com.v2t.puellamagi.foundation.physics.接触运动;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;

/** 供能者每刻提交运动，世界统一解算。持续存在、是否移动和接触后的剩余份量互相独立。 */
public abstract class 维持体 implements 魔力场.载体 {
    private final ServerPlayer 主人;
    private final ResourceKey<Level> 维度;
    private final double 恢复系数;
    private final 方块碰撞 地形;
    private 魔力结构 结构;
    private 球组 轮廓;
    private Vec3 前刻, 位置, 速度 = Vec3.ZERO;
    private 移动表面 已提交表面;
    private double 时间;
    private boolean 逸散;

    protected 维持体(ServerPlayer 主人, 魔力结构 结构, Vec3 起点, double 恢复系数) {
        this.主人 = 主人;
        this.结构 = 结构;
        轮廓=球组.单球(结构.截面().半径());
        this.恢复系数 = 恢复系数;
        维度 = 主人.level().dimension();
        地形 = new 方块碰撞(主人);
        前刻 = 位置 = 起点;
    }

    @Override public final 球组 轮廓() {return 轮廓;}
    protected final void 设置轮廓(球组 形) {
        轮廓=形;
        已提交表面=null;
    }

    protected final boolean 可放置(球组 形) {
        return 地形.可放置(形,位置);
    }

    /** 一次世界步内对外保留上次提交的表面，避免求解顺序改变其他物体看到的边界。 */
    final boolean 相交(AABB 盒) {
        return 轮廓.相交(前刻,盒);
    }
    final 移动表面 表面() {
        if(已提交表面==null) 已提交表面=new 移动表面(前刻,轮廓);
        return 已提交表面;
    }

    /** 仅当平移由某实体的位置驱动时才提供参照。 */
    protected int 平移参照() {return 移动表面.无参照;}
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
        if (时长 <= 0 || 速度.lengthSqr()==0) return;
        var 剩余=速度.scale(时长);
        for(int i=0;i<滑移碰撞.最大接触次数 && 剩余.lengthSqr()>0;i++) {
            var 碰=扫掠(剩余);
            if(碰==null) {
                速度=Vec3.ZERO;
                return;
            }
            if(!碰.命中()) {
                位置=碰.终点();
                return;
            }
            if(碰.目标()!=null) {
                撞击实体(碰);
                return;
            }
            // 当前路段沿地形滑动。回弹只改变后续速度，不重走本段已消耗的路程。
            var 法向=碰.外法向();
            if(法向.lengthSqr()==0) {受力(Vec3.ZERO);return;}
            位置=碰.位置().add(法向.scale(1e-6));
            受力(接触运动.计算(速度,Vec3.ZERO,法向).离面速度(法向,恢复系数));
            剩余=碰.沿面余量();
        }
    }

    /** 每次改向都重新查询实际路径，沿面移动同样会受障碍、实体和承重净空限制。 */
    private 球组扫掠<Entity> 扫掠(Vec3 位移) {
        var 路径 = new 球组扫掠<Entity>(轮廓,位置,位置.add(位移));
        if (!地形.已加载(路径.范围())) return null;
        var 邻近=主人.serverLevel().getEntities((Entity)null,路径.范围(),魔力表面::参与碰撞);
        double 预期上升=路径.终点().y-位置.y;
        double 上升=预期上升;
        for(var e:邻近) {
            if(上升<=0) break;
            if(表面().承重(e)) 上升=移动表面.上方净空(e,上升);
        }
        if(上升<预期上升) {
            路径=new 球组扫掠<>(轮廓,位置,路径.终点().with(Direction.Axis.Y,位置.y+上升));
            受力(速度.multiply(1,0,1));
        }
        var 碰=路径;
        碰.检查(地形);
        // 已经在表面上站稳的物体走接触面的相对运动，其余物体按首次相撞交换冲量。
        for(var e:邻近) {
            if(表面().承重(e) || !可触及(e)) continue;
            var 相对=速度.subtract(e.getDeltaMovement());
            碰.检查(e.getBoundingBox(),e,n->相对.dot(n)<0);
        }
        return 碰;
    }

    private void 撞击实体(球组扫掠<Entity> 碰) {
        时间=0;
        var 法向=碰.外法向();
        var 对方=碰.目标();
        if(法向.lengthSqr()==0) 法向=位置.subtract(对方.getBoundingBox().getCenter()).normalize();
        var 原速=对方.getDeltaMovement();
        var 交换=接触(原速,实体动力.质量(对方),法向.reverse());
        位置=碰.位置();
        实体动力.施加增速(主人,对方,交换.乙速度().subtract(原速),()->可触及(对方));
        受力(交换.甲速度());
    }

    @Override public final void 干涉后(脉冲干涉.响应 变化) {
        if (变化.消散()) {
            逸散 = true;
            时间 = 0;
            return;
        }
        if (!速度.equals(变化.速度())) 运动受扰();
        速度 = 变化.速度();
        if (变化.保留比例() < 1) {
            结构 = new 魔力结构(截面().保留(变化.保留比例()), 结构.维持比例());
            设置轮廓(球组.单球(截面().半径()));
        }
    }

    @Override public final void 步后() {
        if (前刻.equals(位置)) return;
        表面().平移(主人.serverLevel(),位置.subtract(前刻),魔力表面::参与碰撞,平移参照());
        var 从=前刻;
        前刻=位置;
        已提交表面=null;
        移动后(从,位置);
    }
}
