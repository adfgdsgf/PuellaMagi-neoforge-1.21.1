package com.v2t.puellamagi.system.heartseed.weave.physics;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.rope.线体接触;
import com.v2t.puellamagi.foundation.rope.张力;
import com.v2t.puellamagi.foundation.rope.接触跟踪;
import com.v2t.puellamagi.foundation.rope.横向接触;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.system.heartseed.weave.丝线快照;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/** 织命按实际碰撞选取承载对象。几何、法向力与张力交给通用绳索模块。 */
public record 丝线承载(受载路径 路径, List<横向接触> 接触, Map<Integer, Entity> 实体) {
    private static 丝线承载 空载(Vec3 a, Vec3 b, List<Vec3> terrain) {
        return new 丝线承载(受载路径.空载(a,b,terrain),List.of(),Map.of());
    }

    public List<张力.侧压> 侧压() {
        if (路径.受力().isEmpty()) return List.of();
        return 路径.受力().stream().map(point -> {
            var e = 实体.get(point.接触().实体());
            // 同刻前一根线的 push 已改变速度，却还没有移动实体。检测和受力均使用已发生的位移。
            return point.侧压(位移(e), 实体动力.逆质量(e));
        }).toList();
    }

    public void 施力(ServerPlayer caster, List<线体接触> contacts, BooleanSupplier permission) {
        for (var contact : contacts) {
            var e = 实体.get(contact.点().接触().实体());
            实体动力.施加增速(caster,e,contact.增速(),permission);
        }
    }

    private static boolean 可承载(Entity e) {
        return e != null && !e.noPhysics && e.isAlive() && !e.isPassenger() && !e.isVehicle()
                && (e instanceof Mob || e instanceof Boat || e instanceof AbstractMinecart);
    }

    private static Vec3 位移(Entity e) { return e.position().subtract(e.xo, e.yo, e.zo); }

    /** 上一刻的实际线形决定来向。本刻所有约束一起参与求解，包括在原处被移动的线碰到的物体。 */
    public static Optional<丝线承载> 检测(ServerPlayer caster, int rootId, int attachedId, Vec3 a, Vec3 b, List<Vec3> pivots,
                                        受载路径 last, double reach, 碰撞场景 world) {
        var level = caster.serverLevel();
        var scan = new 接触跟踪(last, reach);
        var bodies = new HashMap<Integer, Entity>();
        for (int i = 0; i <= pivots.size(); i++) {
            var span = scan.跨段(i, 横向接触.跨段.取(a, b, pivots, i));
            if (!span.连续()) continue;
            for (var e : level.getEntities(caster, span.搜索范围(), e -> e.getId()!=rootId && e.getId()!=attachedId && 可承载(e))) {
                span.采集(e.getId(), e.getBoundingBox(), 位移(e));
                bodies.put(e.getId(), e);
            }
        }
        var candidates = scan.选取(丝线快照.接触上限);
        if (candidates.isEmpty()) return Optional.of(空载(a,b,pivots));
        return 受载路径.求解(a, b, pivots, candidates, id -> bodies.get(id).getBoundingBox(), world).map(path -> {
            if (path.受力().isEmpty()) return 空载(a,b,pivots);
            var active = path.受力().stream().map(受载路径.受力点::接触).toList();
            return new 丝线承载(path, active, bodies);
        });
    }
}
