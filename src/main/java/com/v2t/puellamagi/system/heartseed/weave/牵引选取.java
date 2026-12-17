package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.OptionalInt;

/** 选择的是一条连接，共用方块的多根线不会因此成为一组。 */
final class 牵引选取 {
    static final double 选线半径 = .15;

    private 牵引选取() {}

    static OptionalInt 瞄准(Player p, 线组快照 group) {
        var candidates = group.各线().stream().filter(entry -> entry.轨迹().目标实体() != 0
                && p.level().getEntity(entry.轨迹().目标实体()) instanceof LivingEntity e
                && e != p && e.isAlive() && !e.isSpectator()).toList();
        if (candidates.isEmpty()) return OptionalInt.empty();
        if (candidates.size() == 1 && group.各线().size() == 1) return OptionalInt.of(candidates.getFirst().编号());
        var eye = p.getEyePosition();
        var stop = p.level().clip(new ClipContext(eye,eye.add(p.getLookAngle().scale(丝线.最长())),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,p)).getLocation();
        var body = new 最近();
        var wire = new 最近();
        for (var entry : candidates) {
            var frame = entry.轨迹();
            var e = p.level().getEntity(frame.目标实体());
            if (e == null) continue;
            var box = e.getBoundingBox().inflate(e.getPickRadius());
            box.clip(eye,stop).ifPresent(hit -> body.命中(entry.编号(),eye.distanceToSqr(hit)));
            var a = frame.线根().orElse(eye);
            var b = box.getCenter();
            var points = new ArrayList<Vec3>();
            points.add(a);
            if (frame.接触().isEmpty()) points.addAll(frame.支点());
            else points.addAll(受载路径.求解(a,b,frame.支点(),frame.接触(),id -> {
                var other = p.level().getEntity(id);
                return other == null ? null : other.getBoundingBox();
            },new 方块碰撞(p)).map(受载路径::支点).orElse(frame.支点()));
            points.add(b);
            路径扫掠.首次(eye,stop,选线半径,points).ifPresent(hit -> wire.命中(entry.编号(),hit.时刻()));
        }
        return body.选中.isPresent() ? body.选中 : wire.选中;
    }

    /** 交点重合时不猜测玩家想拉哪根。 */
    private static final class 最近 {
        private double 距离 = Double.POSITIVE_INFINITY;
        private OptionalInt 选中 = OptionalInt.empty();

        void 命中(int id, double distance) {
            if (distance < 距离) {
                距离 = distance;
                选中 = OptionalInt.of(id);
            } else if (distance == 距离) 选中 = OptionalInt.empty();
        }
    }
}
