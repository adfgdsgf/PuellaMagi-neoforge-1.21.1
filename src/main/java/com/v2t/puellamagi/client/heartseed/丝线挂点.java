package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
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

    static void 清除(Player p) { 挂点.remove(p); }

    public static Optional<丝线挂点> 接续(Player p, int targetId) {
        return p.getExistingData(ModCapabilities.丝线显现).map(group -> group.当前())
                .filter(state -> state.目标实体() == targetId && state.线根().isEmpty())
                .map(state -> {
                    var pose = 丝线手位.读取(p);
                    return new 丝线挂点(p, pose.方向(), pose.悬浮());
                });
    }

    public Vec3 位置(Camera camera, float partial) {
        var frame = 取景(player, camera, partial);
        return floating ? frame.悬浮().线头(side) : frame.手掌(side);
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
        悬浮丝束 悬浮() { return new 悬浮丝束(origin, right, up, forward, p.tickCount + partial, local); }

        Vec3 手掌(int side) {
            var pair = 挂点.get(p);
            var palm = pair == null ? null : pair[side < 0 ? 0 : 1];
            if (!local && palm != null && palm.时刻 == p.tickCount) return p.getPosition(partial).add(palm.点);
            return origin.add(right.scale(side * (local ? .26 : .36)))
                    .add(up.scale(local ? -.23 : -p.getEyeHeight() * .48)).add(forward.scale(local ? .44 : 0));
        }
    }
}
