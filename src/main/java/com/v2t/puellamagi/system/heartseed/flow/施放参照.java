package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.空间参照;
import com.v2t.puellamagi.foundation.world.移动表面;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 只在引出、切换作品时拍下初始参照。不跟随的量始终读取这份快照。 */
record 施放参照(魔力构思 方案, Optional<Entity> 指定, Vec3 起点, Vec3 初向, 空间参照 初始) {
    private static final Vec3 前=new Vec3(0,0,1);

    private boolean 以眼为原点(boolean 引导) {
        return 方案.布置().isEmpty() && 方案.目标().isEmpty() && (引导 || 方案.使用视线());
    }

    static Optional<施放参照> 选取(ServerPlayer 人, 魔力构思 方案) {
        var 对象=方案.目标().flatMap(条件->魔力对象.选取(人,条件));
        if (方案.目标().isPresent() && 对象.isEmpty()) return Optional.empty();
        var 参照物=对象.orElse(人);
        var 初向=参照物==人 ? 人.getLookAngle() : 人.getLookAngle().reverse();
        // 定点只保留初始姿态，目标离开后无需继续持有该实体。
        var 跟踪=方案.跟随位置() || 方案.跟随转身() ? 对象 : Optional.<Entity>empty();
        return Optional.of(new 施放参照(方案,跟踪,人.getEyePosition(),初向,魔力对象.参照(参照物)));
    }

    /** 随行和引导时，返回真正提供原点的实体。只取它的朝向不产生平移依赖。 */
    int 平移参照(ServerPlayer 人, 操纵意图.方式 模式) {
        if (!模式.接手中()) return 移动表面.无参照;
        if (方案.跟随位置()) return 指定.orElseThrow().getId();
        return 以眼为原点(模式==操纵意图.方式.引导) ? 人.getId() : 移动表面.无参照;
    }

    boolean 有效(ServerPlayer 人) {
        if (指定.isEmpty() || 指定.get()==人) return true;
        var e=指定.get();
        return e.isAlive() && !e.isRemoved() && !e.isSpectator() && e.level()==人.level()
                && !e.isInvisibleTo(人) && e.getBoundingBox().distanceToSqr(人.getEyePosition())<=Math.pow(在场魔力团.范围(),2);
    }

    double 初距() {
        double 距离=方案.布置().map(v->v.局部(初始).length()).orElseGet(()->
                指定.map(e->Math.max(e.getBbHeight(),e.getBbWidth())*.5+在场魔力团.最近).orElse(3.));
        return Math.min(距离,在场魔力团.范围());
    }

    /** 调距沿摆放方向，移动输入改变参照系内的偏移。旋转一次即可同时带动两者。 */
    record 导向(空间参照 坐标, Vec3 朝向, double 距离变化) {
        Vec3 目标(double 调定距离, Vec3 偏移) {
            double 有效距离=Math.clamp(调定距离+距离变化,0,在场魔力团.范围());
            return 坐标.中心().add(朝向.scale(有效距离)).add(坐标.转到世界(偏移));
        }
    }

    造型姿态 姿态(ServerPlayer 人,boolean 引导) {
        return 姿态(读取(人,引导,方案.造型().半径()).坐标());
    }

    造型姿态 姿态(空间参照 系) {
        return 方案.布置().map(v->造型姿态.取(方案.造型(),系,v)).orElse(造型姿态.初始);
    }

    导向 读取(ServerPlayer 人, boolean 引导, double 半径) {
        boolean 看向=引导 || 方案.使用视线();
        if (方案.布置().isEmpty()) {
            var 中心=指定.map(e->e.getBoundingBox().getCenter()).orElseGet(()->以眼为原点(引导) ? 人.getEyePosition() : 起点);
            var 方向=看向 ? (指定.orElse(人)==人 ? 人.getLookAngle() : 人.getLookAngle().reverse()) : 初向;
            return new 导向(new 空间参照(中心,初始.半轴(),0,0),方向,0);
        }
        var 当前=指定.map(魔力对象::参照).orElse(初始);
        var 关系=方案.布置().orElseThrow();
        var 系=关系.解析(初始,当前);
        if (看向) 系=new 空间参照(系.中心(),系.半轴(),人.getYRot(),人.getXRot());
        var 目标=关系.目标偏移(系,半径);
        double 长度=目标.length();
        var 方向=长度>1e-8 ? 目标.scale(1/长度) : 系.转到世界(前);
        return new 导向(系,方向,关系.贴面() ? 长度-初距() : 0);
    }
}
