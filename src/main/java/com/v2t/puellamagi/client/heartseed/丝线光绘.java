package com.v2t.puellamagi.client.heartseed;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.client.render.牵引丝线;
import com.v2t.puellamagi.client.transformation.外观目录;
import com.v2t.puellamagi.client.transformation.effect.牵引光丝;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.heartseed.weave.physics.绕线路径;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

import java.util.List;

/** 只解析挂点、折线和松紧。每段交给拾取和悬物使用的同一绘制器。 */
public final class 丝线光绘 {
    private 丝线光绘() {}
    static int 色彩(Player p) {
        var actor = 外观目录.获取(p.getData(ModCapabilities.变身能力).获取模型());
        return actor != null && actor.gait != null && actor.gait.suspension() != null
                ? actor.gait.suspension().color() : 0x77cfff;
    }

    static boolean 可见(Player p) {
        if (!p.hasData(ModCapabilities.丝线显现)) {
            丝线过渡.清除(p);
            丝线挂点.清除(p);
            丝线贴合.清除(p);
            return false;
        }
        return p.isAlive() && !p.isSpectator() && !p.isInvisible()
                && (p != Minecraft.getInstance().player || !客户端复刻管理器.是否分身回放模式());
    }

    public static void 绘制(RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var buffer = mc.renderBuffers().bufferSource();
        boolean used = false;
        for (var player : mc.level.players()) {
            if (!可见(player)) continue;
            绘制(buffer, player, event);
            断丝回弹.绘制(buffer, player, event);
            used = true;
        }
        if (used) {
            buffer.endBatch(牵引丝线.SILK);
            buffer.endBatch(RenderType.lightning());
        }
    }

    private static void 绘制(MultiBufferSource buffers, Player p, RenderLevelStageEvent event) {
        var state = p.getData(ModCapabilities.丝线显现);
        var camera = event.getCamera();
        float partial = camera.getPartialTickTime();
        boolean local = camera.getEntity() == p && !camera.isDetached();
        if (local && p.isScoping()) return;
        double time = p.tickCount + partial;
        var frame = 丝线过渡.读取(p, time);
        var target = state.目标实体() == 0 ? null : p.level().getEntity(state.目标实体());
        var end = target == null ? state.固定点().orElse(null)
                : target.getPosition(partial).add(0, target.getBbHeight() * .5, 0);
        if (end == null) {
            丝线贴合.清除(p);
            if (frame.悬浮() <= 0) return;
        }
        var eye = p.getEyePosition(partial);
        var root = state.线根().orElse(eye);
        var pivots = 丝线贴合.支点(p, state, root, end, partial);
        double length = state.长度(p.level().getGameTime() + partial);
        float taut = end == null ? 0 : (float) Math.clamp(1 + 绕线路径.长度(root, end, pivots) - length, 0, 1);
        var view = camera.getPosition();
        var mount = 丝线挂点.取景(p, camera, partial);
        var stack = event.getPoseStack();
        int color = 色彩(p);
        float seconds = (float) time / 20;
        if (frame.悬浮() > 0) {
            int side = p.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
            var bundle = mount.悬浮();
            var tip = bundle.绘制(stack, buffers, view, frame.悬浮(), side, color, state.线径倍率());
            if (end != null && state.线根().isEmpty())
                连线(stack, buffers, view, pivots, state.线径倍率(), tip, end, seconds, color, taut, (float) frame.悬浮());
        }
        if (end == null) return;
        if (state.线根().isPresent()) {
            连线(stack, buffers, view, pivots, state.线径倍率(), root, end, seconds, color, taut, 1);
        } else {
            for (int side = -1; side <= 1; side += 2) {
                if (frame.手臂(side) <= 0) continue;
                var wrist = mount.手掌(side);
                连线(stack, buffers, view, pivots, state.线径倍率(), wrist, end, seconds, color, taut, (float) frame.手臂(side));
            }
        }
        var tip = end.subtract(view);
        stack.pushPose();
        try {
            stack.translate(tip.x, tip.y, tip.z);
            if (target instanceof ItemEntity) 牵引丝线.wind(stack, buffers, 1, taut, color, seconds);
            牵引光丝.contact(stack, buffers, new Vector3f(), seconds, .7f, color);
        } finally { stack.popPose(); }
    }

    static void 连线(PoseStack stack, MultiBufferSource buffers, Vec3 view, List<Vec3> pivots, float diameter,
                           Vec3 start, Vec3 end, float time, int color, float tension, float gain) {
        for (int i = 0; i <= pivots.size(); i++) {
            var next = i == pivots.size() ? end : pivots.get(i);
            var pos = next.subtract(view);
            stack.pushPose();
            try {
                stack.translate(pos.x, pos.y, pos.z);
                牵引丝线.draw(stack, buffers, start.subtract(next).toVector3f(), time, tension, color, gain, diameter);
            } finally { stack.popPose(); }
            start = next;
        }
    }
}
