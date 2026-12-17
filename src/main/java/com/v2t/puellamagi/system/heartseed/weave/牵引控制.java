package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.断裂运动;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import com.v2t.puellamagi.foundation.rope.张力;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.foundation.rope.绕线传动;
import com.v2t.puellamagi.system.heartseed.weave.physics.丝线承载;
import com.v2t.puellamagi.foundation.world.实体动力;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/** 每份会话独立持有运动轨迹。目标长度来自操作，实际长度由同一条收放曲线供两端采样。 */
final class 牵引控制 {
    private 连线 当前;
    private 受载路径 上刻线形;
    private 丝线快照 轨迹 = 丝线快照.准备;

    private double 路长;
    private double 自然长度;

    double 实际长度(ServerPlayer p) { return 轨迹.工作长度(p.level().getGameTime(), 路长); }

    /** 连上就甩时按初始绕行求解。之后复用实际受载路径，包含侧压引出的新绕点。 */
    double 甩动行程(ServerPlayer p, Vec3 drive) {
        if (线.已断()) return 0;
        var path = 上刻线形 != null ? 上刻线形 : 当前.解析(p).flatMap(pair -> pair.初始路径(p)).orElse(null);
        return path == null ? 0 : 绕线传动.有效行程(path, drive, 心之种配置.绕线摩擦.get());
    }

    private final 实线 线 = new 实线(() -> 悬丝.约束.连线(轨迹,自然长度),() -> {});
    丝线快照 快照() { return 轨迹; }
    List<Vec3> 路径() { return 线.路径(); }
    void 更新(ServerPlayer p, 连线 next, 线材 material) {
        if (next.equals(当前) && material.股数() == 轨迹.股数()) return;
        var previous = 当前;
        当前 = next;
        if (next.已断()) {
            上刻线形 = null;
            线.释放();
            return;
        }
        boolean same = next.同一条(previous);
        if (!same) 上刻线形 = null;
        long now = p.level().getGameTime();
        double speed = 心之种配置.收线速度.get();
        if (same) {
            if (!next.equals(previous)) {
                // 从当前实放长度接手，避免玩家走远之后第一下收线跳回初始长度。
                var base = 轨迹.定长(实际长度(p), now);
                轨迹 = switch (next.方式()) {
                    case 静置 -> base.定长(next.目标长度(), now);
                    case 手势 -> base.收放(next.目标长度(), 心之种配置.牵引限速.get(), now);
                    case 牵身, 滚轮 -> base.收放(next.目标长度(), speed, 心之种配置.收放步长.get(), 心之种配置.牵引限速.get(), now);
                };
            }
        } else {
            var end = next.线头().解析(p).orElse(null);
            if (end == null) return;
            var id = end.实体().map(Entity::getId);
            自然长度 = 路长 = next.目标长度();
            轨迹 = new 丝线快照(next.线根().map(a -> a.位置()), id.isPresent() ? Optional.empty() : Optional.of(end.位置()),
                    id.orElse(0), List.of(), next.目标长度(), next.目标长度(), speed, now);
        }
        轨迹 = 轨迹.并股(material.股数());
    }

    void 结束() { 线.释放(); }

    Optional<连线> 推进(ServerPlayer p, 线材 material) {
        if (当前.已断()) {
            double range = 丝线.最长();
            return 当前.保留(当前.垂线().stream().filter(tail -> 当前.解析(p,tail.原端())
                    .filter(end -> end.位置().distanceToSqr(p.getEyePosition()) <= range * range).isPresent()).toList());
        }
        var live = 牵引(p,material);
        if (live != null) return Optional.of(live);
        if (!线.已断()) return Optional.empty();
        return 当前.保留(线.挂住());
    }

    private 连线 牵引(ServerPlayer p, 线材 material) {
        if (线.已断()) return null;
        var pair = 当前.解析(p).orElse(null);
        if (pair == null) return null;
        var a = pair.起();
        var b = pair.止();
        // 施法者能维持锚点的距离与线材能承受的拉力是两种约束。
        double range = 丝线.最长();
        if (a.位置().distanceToSqr(p.getEyePosition()) > range * range) return null;
        var world = new 方块碰撞(p);
        var bends = 绕线路径.求解(a.位置(), b.位置(), 轨迹.支点(), world).orElse(null);
        if (bends == null) return null;
        var spring = new 张力(心之种配置.线弹性模量.get(), 心之种配置.牵引限速.get(), material.截面());
        long now = p.level().getGameTime();
        路长 = 绕线路径.长度(a.位置(), b.位置(), bends);
        if (当前.手持() && 路长 > range) return null;
        boolean self = 当前.手持() && 轨迹.收紧中(now) && (当前.方式() == 连线.操纵.牵身 || b.实体().isEmpty());
        var next = 轨迹.随行(now, 路长) ? 当前.随行(路长) : 当前;
        自然长度 = next.随行() ? 路长 : 实际长度(p);
        double reel = next.随行() ? 0 : 自然长度 - 轨迹.工作长度(now + 1, 路长);
        double reach = 心之种配置.接触扫掠距离.get();
        var last = bends.equals(轨迹.支点()) ? 上刻线形 : null;
        var load = 丝线承载.检测(p,轨迹.目标实体(),a.位置(),b.位置(),bends,last,reach,world).orElse(null);
        if (load == null) return null;
        var start = 受力端(a,last == null ? null : last.起点(),reach,self);
        var end = 受力端(b,last == null ? null : last.终点(),reach,!self);
        上刻线形 = load.路径();
        var change = spring.求解(start,end,load.路径().支点(),自然长度,load.侧压(),reel);
        var contact = load.接触();
        var points = new java.util.ArrayList<Vec3>();
        points.add(a.位置());
        points.addAll(load.路径().支点());
        points.add(b.位置());
        if (change.断裂()) {
            var velocity = 断裂运动.释放(spring.截面(),change.拉力(),spring.弹性模量(),spring.限速(),Vec3.ZERO,自然长度);
            线.拉断(p,material.股数(),points,load.路径().受力里程(load.路径().主要受力体()),velocity);
            return null;
        }

        if (!bends.equals(轨迹.支点()) || !contact.equals(轨迹.接触())) {
            轨迹 = 轨迹.绕过(bends, contact);
        }
        线.布设(p,points,material,change.拉力());
        a.实体().ifPresent(e -> 实体动力.施加增速(p, e, change.起点增速(), 心之种配置.牵引破坏方块));
        b.实体().ifPresent(e -> 实体动力.施加增速(p, e, change.终点增速(), 心之种配置.牵引破坏方块));
        load.施力(p, change.接触(), 心之种配置.牵引破坏方块);
        return next;
    }

    private static 张力.端 受力端(线端.落点 end,Vec3 previous,double reach,boolean dynamic) {
        var e = end.实体().orElse(null);
        if (e == null) return new 张力.端(end.位置(), Vec3.ZERO, 0);
        // 受控端参与线速和扫掠，但不分摊冲量。
        double inverse = dynamic ? 实体动力.逆质量(e) : 0;
        // 手持端以眼睛、实体端以碰撞箱中心为准。传送和支点切换不折算成一刻的速度。
        var velocity = previous != null && end.位置().distanceToSqr(previous)<=reach*reach
                ? end.位置().subtract(previous) : e.getDeltaMovement();
        return new 张力.端(end.位置(),velocity,inverse);
    }
}
