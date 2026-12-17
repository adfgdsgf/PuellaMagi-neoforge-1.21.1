package com.v2t.puellamagi.system.heartseed.weave.physics;

import com.v2t.puellamagi.system.physics.实体动力;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/** 每条线先跟踪一个横向受力物体。绕障支点属于地形，随物体移动的切点只参与本刻受力。 */
public final class 丝线承载 {
    private 丝线承载() {}

    public record 载荷(横向接触 接触, 横向接触.形变 弯曲, Entity 受力体) {
        public 张力.侧压 侧压() {
            return 弯曲.侧压(受力体.getDeltaMovement(), 实体动力.逆质量(受力体));
        }
    }

    private static boolean 可承载(Entity e) {
        return e != null && !e.noPhysics && e.isAlive() && !e.isPassenger() && !e.isVehicle()
                && (e instanceof Mob || e instanceof Boat || e instanceof AbstractMinecart);
    }

    private static Vec3 位移(Entity e) {
        return e.position().subtract(e.xo, e.yo, e.zo);
    }

    public static Optional<载荷> 检测(ServerPlayer caster, Vec3 a, Vec3 b, List<Vec3> pivots,
                                     Optional<横向接触> previous, double reach, 绕线路径.障碍 world) {
        var level = caster.serverLevel();
        if (previous.isPresent()) {
            var contact = previous.get();
            var target = level.getEntity(contact.实体());
            if (可承载(target) && 位移(target).lengthSqr() <= reach * reach) {
                var held = 试压(contact, target, a, b, pivots, world);
                if (held.isPresent()) return held;
            }
        }

        载荷 best = null;
        double first = Double.POSITIVE_INFINITY;
        for (int i = 0; i <= pivots.size(); i++) {
            var span = 横向接触.跨段.取(a, b, pivots, i);
            var area = new AABB(span.a(), span.b()).inflate(reach, 0, reach).inflate(1e-6);
            for (var e : level.getEntities(caster, area, 丝线承载::可承载)) {
                var movement = 位移(e);
                if (movement.horizontalDistanceSqr() < 1e-10 || movement.lengthSqr() > reach * reach) continue;
                double t = span.进入时刻(e.getBoundingBox(), movement);
                if (!Double.isFinite(t) || t > first || t == first && best != null && e.getId() >= best.受力体.getId()) continue;
                var contact = new 横向接触(i, e.getId(), span.反向(movement));
                var candidate = 试压(contact, e, a, b, pivots, world);
                if (candidate.isEmpty()) continue;
                best = candidate.get();
                first = t;
            }
        }
        return Optional.ofNullable(best);
    }

    private static Optional<载荷> 试压(横向接触 contact, Entity e, Vec3 a, Vec3 b, List<Vec3> pivots, 绕线路径.障碍 world) {
        var shape = contact.解析(a, b, pivots, e.getBoundingBox()).orElse(null);
        if (shape == null) return Optional.empty();
        var span = 横向接触.跨段.取(a, b, pivots, contact.线段());
        if (world.首个(span.a(), shape.左()).isPresent() || world.首个(shape.左(), shape.右()).isPresent()
                || world.首个(shape.右(), span.b()).isPresent()) return Optional.empty();
        return Optional.of(new 载荷(contact, shape, e));
    }
}
