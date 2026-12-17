package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.丝线断裂包;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import com.v2t.puellamagi.system.heartseed.weave.physics.张力;
import com.v2t.puellamagi.system.heartseed.weave.physics.方块碰撞;
import com.v2t.puellamagi.system.heartseed.weave.physics.绕线路径;
import com.v2t.puellamagi.system.heartseed.weave.physics.丝线承载;
import com.v2t.puellamagi.system.physics.实体动力;
import com.v2t.puellamagi.util.网络工具;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/** 每份会话独立持有运动轨迹。目标长度来自操作，实际长度由同一条收放曲线供两端采样。 */
final class 牵引控制 {
    private 连线 当前;
    private 丝线快照 轨迹 = 丝线快照.准备;

    double 实际长度(ServerPlayer p) { return 轨迹.长度(p.level().getGameTime()); }

    void 更新(ServerPlayer p, 丝线 state) {
        var next = state.连接().orElse(null);
        if (next != null && next.equals(当前) && state.材料().股数() == 轨迹.股数()) return;
        var previous = 当前;
        当前 = next;
        if (next == null) {
            轨迹 = 丝线快照.准备;
        } else {
            boolean same = next.同一条(previous);
            long now = p.level().getGameTime();
            double speed = 心之种配置.收线速度.get();
            if (same) {
                // 滚轮只更新收放曲线。目标在两刻之间消失时，由推进统一松线。
                if (next.跟手()) {
                    // 每次输入只走本刻的一段，不把上一轮滚轮的剩余长度叠到手势上。
                    轨迹 = 轨迹.收放(next.目标长度(), 心之种配置.牵引限速.get(), now);
                } else if (next.目标长度() != 轨迹.目标长度()) {
                    轨迹 = 轨迹.收放(next.目标长度(), speed, 心之种配置.收放步长.get(), 心之种配置.牵引限速.get(), now);
                }
            } else {
                var end = next.线头().解析(p).orElse(null);
                if (end == null) return;
                var id = end.实体().map(Entity::getId);
                轨迹 = new 丝线快照(next.线根().map(a -> a.位置()), id.isPresent() ? Optional.empty() : Optional.of(end.位置()),
                        id.orElse(0), List.of(), next.目标长度(), next.目标长度(), speed, now);
            }
        }
        轨迹 = 轨迹.并股(state.材料().股数());
        p.setData(ModCapabilities.丝线显现, 轨迹);
    }

    void 结束(ServerPlayer p) {
        当前 = null;
        轨迹 = 丝线快照.准备;
        p.removeData(ModCapabilities.丝线显现);
    }

    boolean 推进(ServerPlayer p, 线材 material) {
        if (当前 == null) return true;
        var pair = 当前.解析(p).orElse(null);
        if (pair == null) return false;
        var a = pair.起();
        var b = pair.止();
        // 施法者能维持锚点的距离与线材能承受的拉力是两种约束。
        double range = 丝线.最长();
        if (a.位置().distanceToSqr(p.getEyePosition()) > range * range) return false;
        var world = new 方块碰撞(p);
        var bends = 绕线路径.求解(a.位置(), b.位置(), 轨迹.支点(), world).orElse(null);
        if (bends == null) return false;
        var spring = new 张力(心之种配置.线弹性模量.get(), 心之种配置.牵引限速.get(), material.截面());
        long now = p.level().getGameTime();
        double length = 轨迹.长度(now);
        Optional<丝线承载.载荷> load = Optional.empty();
        if (a.实体().isEmpty() && b.实体().isEmpty()) {
            // 两端均有支撑时才能承受侧向载荷。地形改变后按新的跨段重新检测。
            load = 丝线承载.检测(p, a.位置(), b.位置(), bends,
                    bends.equals(轨迹.支点()) ? 轨迹.接触() : Optional.empty(), 心之种配置.接触扫掠距离.get(), world);
        }
        var path = load.map(c -> c.弯曲().插入(bends, c.接触().线段())).orElse(bends);
        var change = spring.求解(受力端(a), 受力端(b), path, length,
                load.map(丝线承载.载荷::侧压).orElse(张力.侧压.无), length - 轨迹.长度(now + 1));
        var contact = load.map(丝线承载.载荷::接触);
        if (change.断裂()) {
            网络工具.发送给追踪者和自己(p, new 丝线断裂包(p.getId(), 轨迹.绕过(bends, contact)));
            return false;
        }

        if (!bends.equals(轨迹.支点()) || !contact.equals(轨迹.接触())) {
            轨迹 = 轨迹.绕过(bends, contact);
            p.setData(ModCapabilities.丝线显现, 轨迹);
        }
        a.实体().ifPresent(e -> 实体动力.施加增速(p, e, change.起点增速(), 心之种配置.牵引破坏方块));
        b.实体().ifPresent(e -> 实体动力.施加增速(p, e, change.终点增速(), 心之种配置.牵引破坏方块));
        load.ifPresent(c -> 实体动力.施加增速(p, c.受力体(), change.侧向增速(), 心之种配置.牵引破坏方块));
        return true;
    }

    private static 张力.端 受力端(线端.落点 end) {
        var e = end.实体().orElse(null);
        if (e == null) return new 张力.端(end.位置(), Vec3.ZERO, 0);
        double inverse = 实体动力.逆质量(e);
        return new 张力.端(end.位置(), inverse == 0 ? Vec3.ZERO : e.getDeltaMovement(), inverse);
    }
}
