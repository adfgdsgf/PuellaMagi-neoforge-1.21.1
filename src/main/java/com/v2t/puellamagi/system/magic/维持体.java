package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.foundation.energy.脉冲干涉;
import com.v2t.puellamagi.foundation.physics.双体冲量;
import com.v2t.puellamagi.foundation.physics.承压表面;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.foundation.world.移动表面;
import com.v2t.puellamagi.foundation.geometry.球组;
import net.minecraft.world.entity.Entity;
import com.v2t.puellamagi.foundation.geometry.球组扫掠;
import com.v2t.puellamagi.foundation.magic.魔力结构;
import com.v2t.puellamagi.foundation.physics.柔性接触;
import com.v2t.puellamagi.foundation.physics.位置追随;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;


/** 供能者每刻提交运动，世界统一解算。持续存在、是否移动和接触后的剩余份量互相独立。 */
public abstract class 维持体 implements 魔力场.载体 {
    private final ServerPlayer 主人;
    private final ResourceKey<Level> 维度;
    /** 保留可供继续承重的厚度，独立于动量交换的恢复系数。 */
    private static final double 保留厚度比=.30;
    private final double 恢复系数;
    private final 方块碰撞 地形;
    private 魔力结构 结构;
    private 球组 轮廓,已提交轮廓,原形,期望;
    private Vec3 前刻, 位置, 速度 = Vec3.ZERO;
    private 移动表面 已提交表面;
    private 承压表面 承压;
    private double 时间;
    private 位置追随 驱动力;
    private boolean 逸散;

    protected 维持体(ServerPlayer 主人, 魔力结构 结构, Vec3 起点, double 恢复系数) {
        this.主人 = 主人;
        this.结构 = 结构;
        设置轮廓(球组.单球(结构.截面().半径()));
        this.恢复系数 = 恢复系数;
        维度 = 主人.level().dimension();
        地形 = new 方块碰撞(主人);
        前刻 = 位置 = 起点;
    }

    @Override public final 球组 轮廓() {return 轮廓;}
    protected final void 设置轮廓(球组 形) {
        承压=null;
        轮廓=已提交轮廓=原形=期望=形;
        已提交表面=null;
    }

    protected final void 目标轮廓(球组 形) {期望=形;}

    /** 形变只改本步几何。上一帧的碰撞面保留到步后，承载位移由实际接触点产生。 */
    protected final void 展开至(Vec3 中心,球组 形,位置追随 推力) {
        if(形.各球().size()!=轮廓.各球().size()) 承压=null;
        位置=中心;
        轮廓=原形=期望=形;
        驱动(Vec3.ZERO,推力);
    }

    protected final boolean 可放置(球组 形) {
        return 地形.可放置(形,位置);
    }

    /** 一次世界步内对外保留上次提交的表面，避免求解顺序改变其他物体看到的边界。 */
    public boolean 实体化() {return true;}
    public com.v2t.puellamagi.foundation.physics.环境动力 动力() {return com.v2t.puellamagi.foundation.physics.环境动力.空;}
    public boolean 约束中() {return false;}
    public 接触感应 感应器() {return null;}
    final com.v2t.puellamagi.foundation.physics.路径约束 路径() {
        var 点=接触轮廓().各球();
        return new com.v2t.puellamagi.foundation.physics.路径约束(
                位置().add(点.getFirst().偏移()),位置().add(点.getLast().偏移()));
    }
    protected final double 驱动冲量() {return 驱动力==null?0:驱动力.每刻冲量();}
    final double 巡航速度() {return 驱动力==null?0:驱动力.巡航速度();}
    protected 移动表面 接触面(Entity 实体,AABB 盒) {
        return 已提交轮廓.相交(前刻,盒) ? 表面() : null;
    }
    final 移动表面 表面() {
        if(已提交表面==null) 已提交表面=new 移动表面(前刻,已提交轮廓);
        return 已提交表面;
    }

    /** 地形求解保留未受外部载荷的形状。实体碰撞和同步读取同一份受压轮廓。 */
    public final 球组 接触轮廓() {return 已提交轮廓;}

    final 承压表面.接触区 测量承压(AABB 盒,double 高度) {
        return 承压表面.测量(轮廓,已提交轮廓,前刻,盒,高度,保留厚度比,地形);
    }

    final double 承压阻力() {
        // 以驱动在一刻巡航行程内能做的功标定一个原始直径的阻力。
        return 驱动冲量()*巡航速度()/(2*截面().半径());
    }

    final void 压入(承压表面.接触区 区,double 行程) {
        if(承压==null) 承压=new 承压表面(轮廓,保留厚度比);
        承压.压入(轮廓,区,行程);
        已提交轮廓=承压.轮廓(轮廓,位置,地形);
        已提交表面=null;
    }

    private 球组 载荷后轮廓() {
        if(承压==null) return 轮廓;
        double 回复=驱动力.复位比例(截面().半径()*2,恢复系数);
        if(承压.回复(回复,移动表面.最小行程)) return 承压.轮廓(轮廓,位置,地形);
        承压=null;
        return 轮廓;
    }

    /** 仅当平移由某实体的位置驱动时才提供参照。 */
    protected int 平移参照() {return 移动表面.无参照;}
    /** 目标和参照碰撞盒必须取自同一运动步；网络更新可能落在驱动和世界结算之间。 */
    protected record 参照帧(Vec3 位置,AABB 边界,Vec3 目标) {
        public 参照帧(AABB 边界,Vec3 目标) {this(边界.getCenter(),边界,目标);}
        public 参照帧(Entity 来源,Vec3 目标) {this(来源.position(),来源.getBoundingBox(),目标);}
        public Vec3 偏移() {return 目标.subtract(位置);}
    }
    protected 参照帧 参照快照() {return null;}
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

    protected final void 驱动(Vec3 新速,位置追随 推力) {
        驱动力=推力;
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
        if(时长<=0 || 速度.lengthSqr()==0 && 轮廓==期望) return;
        var 位移=速度.scale(时长);
        var 范围=轮廓.范围(位置).minmax(期望.范围(位置.add(位移))).inflate(移动表面.探距);
        if(!地形.已加载(范围)) {
            速度=Vec3.ZERO;
            return;
        }
        var 邻近=主人.serverLevel().getEntities((Entity)null,范围,魔力表面::参与碰撞);
        double 上升=位移.y;
        for(var e:邻近) {
            if(上升<=0) break;
            if(表面().承重(e)) 上升=移动表面.上方净空(e,上升);
        }
        if(上升<位移.y) {
            位移=new Vec3(位移.x,上升,位移.z);
            受力(速度.multiply(1,0,1));
        }
        var 结果=求形(位移,时长);
        球组扫掠<Entity> 碰=null;
        for(var e:邻近) {
            if(!实体化() || 表面().承重(e) || !可触及(e)) continue;
            if(碰==null) 碰=new 球组扫掠<>(轮廓,位置,结果.形(),结果.位置());
            var 相对=速度.subtract(e.getDeltaMovement());
            碰.检查(e.getBoundingBox(),e,n->相对.dot(n)<0);
        }
        boolean 撞击=碰!=null && 碰.命中();
        if(撞击) 结果=求形(位移.scale(碰.比例()),时长*碰.比例());
        位置=结果.位置();
        轮廓=结果.形();
        原形=期望;
        if(!结果.速度().equals(速度)) 受力(结果.速度());
        if(撞击) 撞击实体(碰);
    }

    private 柔性接触.结果 求形(Vec3 位移,double 时长) {
        var 流动性=结构.流动性(轮廓);
        var 路=结构.随形(地形,位置,位置.add(位移),轮廓,原形,期望,驱动力,时长);
        var 参照=参照快照();
        if(参照!=null) 路.约束原形(参照.目标(),期望);
        return 路.推进(速度,恢复系数,流动性,参照==null?null:参照.边界());
    }

    private void 撞击实体(球组扫掠<Entity> 碰) {
        时间=0;
        var 法向=碰.外法向();
        var 对方=碰.目标();
        if(法向.lengthSqr()==0) 法向=位置.subtract(对方.getBoundingBox().getCenter()).normalize();
        var 原速=对方.getDeltaMovement();
        var 交换=接触(原速,实体动力.质量(对方),法向.reverse());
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
        var 新形=载荷后轮廓();
        if (前刻.equals(位置) && 已提交轮廓==新形) return;
        if(实体化()) 表面().平移(主人.serverLevel(),位置,新形,魔力表面::参与碰撞,平移参照());
        var 从=前刻;
        前刻=位置;
        已提交轮廓=新形;
        已提交表面=null;
        移动后(从,位置);
    }
}
