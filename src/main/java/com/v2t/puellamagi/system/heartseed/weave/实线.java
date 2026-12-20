package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.system.heartseed.cost.魔力观测;
import com.v2t.puellamagi.system.heartseed.cost.魔力观测.指标;
import com.v2t.puellamagi.foundation.rope.随动接触;
import com.v2t.puellamagi.foundation.physics.拉伸曲线;
import com.v2t.puellamagi.foundation.rope.断裂运动;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.丝线断裂包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.foundation.rope.弧长路径;
import com.v2t.puellamagi.foundation.rope.线体分割;
import com.v2t.puellamagi.foundation.rope.承力线;
import com.v2t.puellamagi.foundation.rope.拦截场;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** 一条已展开的线在世界中的登记。任何布线方式只提供路径、线材和既有的拉力。 */
public final class 实线 {
    public static 拦截场<实线> 建场() {
        return new 拦截场<>((实线, 类别, 分担) -> {
            魔力观测.记录(实线.主人, switch (类别) {
                case 承伤 -> 指标.承伤;
                case 冲击 -> 指标.迎击能量;
            }, 分担);
            丝线掌控.拦截(实线.主人, 实线.线.材料(), 类别, 分担);
        });
    }

    private ServerPlayer 主人;
    private ServerLevel 世界;
    private 承力线 线;
    private final 拉伸曲线.历史 形变 = new 拉伸曲线.历史();
    double 永久应变() { return 形变.永久应变(); }
    void 延展(double strain) { 形变.提交(strain); }
    private int 股数;
    private final Runnable 变更;
    private final Supplier<悬丝.约束> 约束;
    private List<悬丝> 断后;

    实线(Supplier<悬丝.约束> anchors,Runnable changed) {
        约束 = anchors;
        变更 = changed;
    }

    double 拉力() { return 线 == null ? 0 : 线.拉力(); }
    List<悬丝> 挂住() { return 断后; }
    boolean 已断() { return 断后 != null; }

    void 布设(ServerPlayer owner, List<Vec3> path, 线材 material, double tension) {
        if (已断()) return;
        if (世界 != owner.serverLevel()) 释放();
        世界 = owner.serverLevel();
        主人 = owner;
        股数 = material.股数();
        线 = new 承力线(path,material.物性(),tension,形变);
        世界.getData(模组附件.在场丝线).设置(this, 线);
    }

    承力线 线体() { return 线; }

    void 击断(随动接触 hit,Vec3 point,double radius) {
        击断(new 路径扫掠.命中(hit.时刻(),hit.里程(),point,hit.法向(),point),radius);
        世界.getExistingData(模组附件.在场丝线).ifPresent(field -> {
            field.移除(this);
            清空检查(世界,field);
        });
    }

    private void 击断(路径扫掠.命中 hit,double radius) {
        var velocity = 线.断裂响应(hit,radius,心之种配置.牵引限速.get());
        断裂(主人,股数,线.断开(hit,radius),velocity);
    }

    void 拉断(ServerPlayer owner, int strands, List<Vec3> path,double cut,断裂运动 velocity) {
        var arc = new 弧长路径(path);
        double distance = cut<0 ? arc.长度()*.5 : Math.clamp(cut,0,arc.长度());
        断裂(owner,strands,线体分割.断开(arc,List.of(distance)),velocity);
    }

    private void 断裂(ServerPlayer owner, int strands, List<线体分割.残段> pieces, 断裂运动 velocity) {
        魔力观测.记录(owner, 指标.断裂, 1);
        var result = 约束.get().分配(pieces,strands,owner.level().getGameTime(),velocity);
        断后 = result.挂住();
        下落(owner,result.脱落(),strands,velocity);
    }

    static void 下落(ServerPlayer owner,List<悬丝.落段> parts,int strands,断裂运动 velocity) {
        if(!parts.isEmpty()) 网络工具.发送给追踪者和自己(owner,new 丝线断裂包(owner.getId(),parts,strands,velocity));
    }

    /** 同一击可能打断多个重叠截面。等场内所有命中结算完再换线，避免中途重建使后续命中失效。 */
    public static final class 拦截批次 implements AutoCloseable {
        private final ServerLevel 世界;
        private final 拦截场<实线> 场;
        private final LinkedHashSet<Runnable> 通知 = new LinkedHashSet<>();

        public 拦截批次(ServerLevel 世界) {
            this.世界 = 世界;
            场 = 世界.getExistingData(模组附件.在场丝线).orElse(null);
        }

        private BiConsumer<实线, 路径扫掠.命中> 断裂(double 半径) {
            return (线, 命中) -> {
                线.击断(命中, 半径);
                通知.add(线.变更);
            };
        }

        public java.util.Optional<拦截场.结果> 首层(Vec3 起点, Vec3 终点, double 半径, double 伤害) {
            if (场 == null || 场.空()) return java.util.Optional.empty();
            return 场.首层(起点, 终点, 半径, 伤害, 心之种配置.承伤换算.get(), 断裂(半径));
        }

        @Override public void close() {
            if (场 == null) return;
            清空检查(世界, 场);
            通知.forEach(Runnable::run);
        }
    }

    void 释放() {
        if (世界 != null) {
            世界.getExistingData(模组附件.在场丝线).ifPresent(field -> {
                field.移除(this);
                清空检查(世界,field);
            });
        }
        断后 = null;
        主人 = null;
        世界 = null;
        线 = null;
    }

    private static void 清空检查(ServerLevel world, 拦截场<实线> field) {
        if (field.空()) world.removeData(模组附件.在场丝线);
    }

    public static void 离场(ServerLevel world, ServerPlayer owner) {
        world.getExistingData(模组附件.在场丝线).ifPresent(field -> {
            field.移除若(line -> line.主人 == owner);
            清空检查(world,field);
        });
    }

    public static java.util.Optional<拦截场.飞行结果> 碰撞(ServerLevel world, Vec3 start, Vec3 until,
                                                       Vec3 v, double radius, double mass) {
        try (var 批次 = new 拦截批次(world)) {
            if (批次.场 == null) return java.util.Optional.empty();
            return 批次.场.碰撞(start, until, v, radius, mass, 批次.断裂(radius));
        }
    }

    public static 拦截场.结果 扫过(ServerLevel world, Vec3 start, Vec3 end, double radius, double damage) {
        try (var 批次 = new 拦截批次(world)) {
            if (批次.场 == null || damage <= 0) return new 拦截场.结果(damage, end);
            return 批次.场.扫过(start, end, radius, damage, 心之种配置.承伤换算.get(), 批次.断裂(radius));
        }
    }
}
