package com.v2t.puellamagi.system.heartseed.weave.physics;

import com.v2t.puellamagi.foundation.rope.绳材;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import net.minecraft.server.level.ServerLevel;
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

/** 织命按实际碰撞选取承载对象。几何、法向力与张力交给通用绳索模块。 */
public record 丝线承载(受载路径 路径, List<横向接触> 接触, Map<Integer, 采样> 物体, double 首触) {
    record 采样(Entity 实体, Vec3 位移) {}

    private static 丝线承载 空载(Vec3 a, Vec3 b, List<Vec3> terrain) {
        return new 丝线承载(受载路径.空载(a,b,terrain),List.of(),Map.of(),0);
    }

    public List<张力.侧压> 侧压() {
        if (路径.受力().isEmpty()) return List.of();
        return 路径.受力().stream().map(point -> {
            var body = 物体.get(point.接触().实体());
            // 用同一刻已经发生的位移构建快照。段内速度变化由联算统一累计。
            return point.侧压(body.位移, 实体动力.逆质量(body.实体));
        }).toList();
    }

    public void 汇入(ServerPlayer owner,实体动力.合力 forces,List<线体接触> contacts,绳材 rope) {
        for (var contact : contacts) {
            var body = 物体.get(contact.点().接触().实体()).实体;
            forces.加入(body,contact.增速());
            if (body instanceof Mob mob) 丝线切入.结算(owner,mob,contact,rope);
        }
    }

    public static boolean 可承载(Entity e) {
        return e != null && !e.noPhysics && e.isAlive() && !e.isPassenger() && !e.isVehicle()
                && (e instanceof Mob || e instanceof Boat || e instanceof AbstractMinecart);
    }

    public static void 记录位移(Entity e, Vec3 actual) {
        if (!(e.level() instanceof ServerLevel level) || !level.hasData(ModCapabilities.在场丝线)) return;
        double reach = 心之种配置.接触扫掠距离.get();
        if (actual.lengthSqr() <= reach*reach || !可承载(e)) return;
        level.getData(ModCapabilities.在场丝线).扫掠().登记(level.getGameTime(),e.getId(),e.position(),e.getBoundingBox(),actual);
    }

    /** 远距离移动只采用原版裁剪后登记的实际行程，传送不参与扫掠。 */
    public static void 快速经过(ServerLevel level,net.minecraft.world.phys.AABB bounds,
                            java.util.function.BiConsumer<Entity,Vec3> visitor) {
        var field=level.getExistingData(ModCapabilities.在场丝线).orElse(null);
        if (field==null) return;
        long tick=level.getGameTime();
        field.扫掠().查询(tick,bounds,id -> {
            var e=level.getEntity(id);
            if (!可承载(e)) return;
            var motion=field.扫掠().位移(tick,id,e.position());
            if (motion.lengthSqr()>0) visitor.accept(e,motion);
        });
    }

    /** 上一刻的实际线形决定来向。本刻所有约束一起参与求解，包括在原处被移动的线碰到的物体。 */
    public static Optional<丝线承载> 检测(ServerPlayer caster, int rootId, int attachedId, Vec3 a, Vec3 b, List<Vec3> pivots,
                                        受载路径 last, double reach, 碰撞场景 world) {
        var level = caster.serverLevel();
        var scan = new 接触跟踪(last, reach);
        var bodies = new HashMap<Integer, 采样>();
        for (int i = 0; i <= pivots.size(); i++) {
            var span = scan.跨段(i, 横向接触.跨段.取(a, b, pivots, i));
            if (!span.连续()) continue;
            var bounds = span.搜索范围();
            快速经过(level,bounds,(e,motion) -> {
                int id=e.getId();
                if (id==rootId || id==attachedId) return;
                span.采集行程(id,e.getBoundingBox(),motion);
                bodies.put(id,new 采样(e,motion));
            });
            for (var e : level.getEntities(caster, bounds, e -> e.getId()!=rootId && e.getId()!=attachedId && 可承载(e))) {
                var motion = e.position().subtract(e.xo,e.yo,e.zo);
                if (motion.lengthSqr() > reach*reach) continue;
                span.采集(e.getId(),e.getBoundingBox(),motion);
                bodies.putIfAbsent(e.getId(),new 采样(e,motion));
            }
        }
        var candidates = scan.选取(丝线快照.接触上限);
        if (candidates.isEmpty()) return Optional.of(空载(a,b,pivots));
        return 受载路径.求解(a, b, pivots, candidates, id -> bodies.get(id).实体.getBoundingBox(), world).map(path -> {
            if (path.受力().isEmpty()) return 空载(a,b,pivots);
            var active = path.受力().stream().map(受载路径.受力点::接触).toList();
            return new 丝线承载(path,active,bodies,scan.首触(active));
        });
    }
}
