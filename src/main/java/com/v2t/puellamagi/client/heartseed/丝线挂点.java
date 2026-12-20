package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.client.transformation.model.悬物渲染;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.animation.操作手位;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Optional;
import java.util.WeakHashMap;

/** 活线和入手动画共用同一个挂点。手位取自拾取前，位置随镜头和骨骼实时更新。 */
public record 丝线挂点(Player player, int side, boolean floating) {
    private record 掌位(Vec3 点, int 时刻) {}
    private static final WeakHashMap<Player, 掌位[]> 挂点 = new WeakHashMap<>();

    static void 记录手掌(Player p, boolean left, Vector3f palm) {
        float partial = Minecraft.getInstance().gameRenderer.getMainCamera().getPartialTickTime();
        float yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot);
        var relative = new Vec3(palm.x, palm.y, -palm.z).scale(角色骨架.UNIT).yRot(-yaw * Mth.DEG_TO_RAD);
        if (p.isCrouching()) relative = relative.add(0, 2 * 角色骨架.UNIT, 0);
        挂点.computeIfAbsent(p, ignored -> new 掌位[2])[left ? 0 : 1] = new 掌位(relative, p.tickCount);
    }

    private static final WeakHashMap<Player, 前臂[]> 近景 = new WeakHashMap<>();

    /** 手在世界之后绘制。只保存手相对相机的变换，下一帧由当前镜头还原，不继承上一帧的转头。 */
    static double 记录前臂(Player p, boolean left, Matrix4f transform, 掌部接触 wrist) {
        var hand = new Matrix4f(RenderSystem.getProjectionMatrix())
                .mul(RenderSystem.getModelViewMatrix()).mul(transform);
        var pair = 近景.computeIfAbsent(p, ignored -> new 前臂[2]);
        int index = left ? 0 : 1;
        var last = pair[index];
        pair[index] = new 前臂(hand,wrist,p.tickCount);
        return last == null ? Double.NaN : last.出口;
    }

    static void 清除(Player p) { 挂点.remove(p); 近景.remove(p); }

    private static final class 前臂 {
        final Matrix4f 投影;
        final 掌部接触 手腕;
        final int 时刻;
        double 出口 = Double.NaN;

        前臂(Matrix4f projection, 掌部接触 wrist, int tick) {
            投影 = projection;
            手腕 = wrist;
            时刻 = tick;
        }

        Vec3 出线(视角 frame, Matrix4f projection, Vec3 toward) {
            // 手与世界的 FOV 可以不同。先逆投影到相机空间，再在手臂局部坐标解出接触面。
            var hand = new Matrix4f(projection).invert().mul(投影);
            var delta = toward.subtract(frame.origin);
            var local = new Matrix4f(hand).invert().transformProject(new Vector3f(
                    (float)delta.dot(frame.right), (float)delta.dot(frame.up), (float)-delta.dot(frame.forward)));
            double angle = 手腕.引出角(new Vec3(local));
            var contact = 手腕.截面(angle, 手腕.腕位(), 0);
            var point = hand.transformProject(contact.toVector3f());
            if (!point.isFinite() || point.z >= 0) return null;
            出口 = angle;
            return frame.origin.add(frame.right.scale(point.x)).add(frame.up.scale(point.y))
                    .subtract(frame.forward.scale(point.z));
        }
    }

    public static Optional<丝线挂点> 接续(Player p, int targetId) {
        return p.getExistingData(模组附件.丝线显现)
                .flatMap(group -> group.各线().stream().map(entry -> entry.轨迹())
                        .filter(state -> state.目标实体() == targetId && state.手持()).findFirst())
                .map(state -> {
                    var pose = 丝线手位.读取(p);
                    return new 丝线挂点(p, pose.方向(), pose.悬浮());
                });
    }

    public Vec3 位置(Camera camera, float partial) {
        var frame = 取景(player, camera, partial);
        return floating ? frame.悬浮(camera).出口(side,丝线过渡.尾部(player)) : frame.手掌(side);
    }

    static 视角 取景(Player p, Camera camera, float partial) {
        boolean local = camera.getEntity() == p && !camera.isDetached();
        float yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot);
        var right = local ? new Vec3(camera.getLeftVector()).scale(-1) : Vec3.directionFromRotation(0, yaw + 90);
        var up = local ? new Vec3(camera.getUpVector()) : new Vec3(0, 1, 0);
        var forward = local ? new Vec3(camera.getLookVector()) : Vec3.directionFromRotation(0, yaw);
        var origin = local ? camera.getPosition() : p.getEyePosition(partial);
        return new 视角(p, partial, origin, right, up, forward, local);
    }

    record 视角(Player p, float partial, Vec3 origin, Vec3 right, Vec3 up, Vec3 forward, boolean local) {
        悬浮丝束 悬浮(Camera camera) {
            return new 悬浮丝束(origin,right,up,forward,p.tickCount + partial,local,悬物渲染.托物点(p,camera));
        }

        Vec3 出线点(int side, Matrix4f projection, Vec3 toward) {
            if (local && !Minecraft.getInstance().options.hideGui) {
                var pair = 近景.get(p);
                var arm = pair == null ? null : pair[side < 0 ? 0 : 1];
                if (arm != null && p.tickCount - arm.时刻 <= 1) {
                    var contact = arm.出线(this, projection, toward);
                    if (contact != null) return contact;
                }
            }
            return 手掌(side);
        }

        Vec3 手掌(int side) {
            var pair = 挂点.get(p);
            var palm = pair == null ? null : pair[side < 0 ? 0 : 1];
            if (!local && palm != null && palm.时刻 == p.tickCount) return p.getPosition(partial).add(palm.点);
            if(!local) return 操作手位.出线(p,partial,side);
            return origin.add(right.scale(side*.26)).add(up.scale(-.23)).add(forward.scale(.44));
        }
    }
}
