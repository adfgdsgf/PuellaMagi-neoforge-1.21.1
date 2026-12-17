package com.v2t.puellamagi.client.heartseed;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.client.input.指向输入;
import com.v2t.puellamagi.client.transformation.effect.牵引光丝;
import com.v2t.puellamagi.client.transformation.effect.辉光;
import com.v2t.puellamagi.client.transformation.外观目录;
import com.v2t.puellamagi.client.选中目标追踪器;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.foundation.client.render.出线轨迹;
import com.v2t.puellamagi.foundation.client.render.牵引丝线;
import com.v2t.puellamagi.foundation.rope.弧长路径;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.weave.丝线快照;
import com.v2t.puellamagi.system.heartseed.weave.丝线技能;
import com.v2t.puellamagi.system.heartseed.weave.悬丝;
import com.v2t.puellamagi.system.heartseed.weave.牵引选取;
import com.v2t.puellamagi.system.heartseed.weave.环绕图;
import com.v2t.puellamagi.system.heartseed.weave.环绕线组;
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
import java.util.HashSet;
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
        return 玩家可见(p) && p.getExistingData(ModCapabilities.丝线显现)
                .map(com.v2t.puellamagi.system.heartseed.weave.线组快照::操纵中).orElse(false);
    }

    private static boolean 玩家可见(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.isInvisible()
                && (p != Minecraft.getInstance().player || !客户端复刻管理器.是否分身回放模式());
    }

    public static void 绘制(RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var buffer = mc.renderBuffers().bufferSource();
        boolean used = false;
        for (var player : mc.level.players()) {
            boolean active = player.hasData(ModCapabilities.丝线显现);
            if (!active) 丝线贴合.清除(player);
            if (!active || !player.getData(ModCapabilities.丝线显现).操纵中()) {
                丝线过渡.清除(player);
                丝线挂点.清除(player);
            }
            if (!玩家可见(player)) continue;
            var wrap = player.getExistingData(ModCapabilities.环绕显现).orElse(环绕线组.空);
            if (!active && wrap.各笔().isEmpty() && !断丝回弹.存在(player)) continue;
            var tails = player.getExistingData(ModCapabilities.环绕悬丝).orElse(悬丝.集合.空);
            if (!wrap.各笔().isEmpty() || !tails.各段().isEmpty()) 贴身(buffer,player,event,wrap,tails);
            if (active) {
                var group = player.getData(ModCapabilities.丝线显现);
                丝线贴合.保留(player,group);
                int selected = 0;
                if (player == mc.player && mc.getCameraEntity() == player && mc.screen == null && group.操纵中()) {
                    selected = 选中目标追踪器.视线()
                            .map(ray -> 牵引选取.高亮(player,group,ray)).orElse(0);
                    int drag = 指向输入.正在拖动(
                            丝线技能.INSTANCE.获取ID());
                    if (selected == 0) selected = drag;
                }
                for (var entry : group.各线())
                    绘制(buffer, player, event,entry.编号(),entry.轨迹(),selected != 0 && selected == entry.编号());
            }
            断丝回弹.绘制(buffer, player, event);
            used = true;
        }
        if (used) {
            buffer.endBatch(牵引丝线.SILK);
            buffer.endBatch(RenderType.lightning());
        }
    }

    private static void 贴身(MultiBufferSource buffers, Player p, RenderLevelStageEvent event, 环绕线组 wrap, 悬丝.集合 tails) {
        var camera = event.getCamera();
        float t = camera.getPartialTickTime();
        double yaw = Math.toRadians(net.minecraft.util.Mth.rotLerp(t,p.yBodyRotO,p.yBodyRot));
        boolean local = camera.getEntity() == p && !camera.isDetached();
        var knots = new HashSet<悬丝.挂点>();
        var base = p.getPosition(t);
        double radius = 环绕图.半径(p);
        int color = 色彩(p);
        float seconds = (p.tickCount+t)/20;
        for (var stroke : wrap.各笔()) {
            knots.add(stroke.挂点());
            var path = stroke.展开(base,radius,p.getBbHeight(),yaw);
            牵引丝线.沿路径(event.getPoseStack(),buffers,camera.getPosition(),path.subList(1,path.size()-1),
                    path.getFirst(),path.getLast(),seconds,color,local ? .34f : 1,1);
        }
        // 原端的标记在断前、断后保持相同。位置重合的端点只画一个结。
        for (var line : tails.各段()) knots.add(line.固定());
        var out = buffers.getBuffer(RenderType.lightning());
        var halo = new 辉光(event.getPoseStack(),out,seconds,color);
        var core = new 辉光(event.getPoseStack(),out,seconds,0xe4fbff);
        float power = local ? .26f : .86f;
        for (var knot : knots) {
            var v = knot.贴身位置(base,radius,p.getBbHeight(),yaw).subtract(camera.getPosition()).toVector3f();
            halo.diamond(v.x,v.y,v.z,.047f,power*.18f);
            halo.diamond(v.x,v.y,v.z,.025f,power*.52f);
            core.diamond(v.x,v.y,v.z,.014f,power);
        }
    }

    private static void 绘制(MultiBufferSource buffers, Player p, RenderLevelStageEvent event, int id,
                           丝线快照 state, boolean selected) {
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
            if (frame.悬浮() <= 0) return;
        }
        var root = state.起点(p,partial).orElse(null);
        if (root == null) return;
        var pivots = 丝线贴合.支点(p, id, state, root, end, partial);
        double span = end == null ? 0 : 绕线路径.长度(root, end, state.支点());
        double length = state.工作长度(p.level().getGameTime() + partial, span);
        float taut = end == null ? 0 : (float) Math.clamp(1 + 绕线路径.长度(root, end, pivots) - length, 0, 1);
        var cast = state.手持() && end != null ? 丝线贴合.出线(p,id,span,partial) : 出线轨迹.完成;
        var view = camera.getPosition();
        var mount = 丝线挂点.取景(p, camera, partial);
        var stack = event.getPoseStack();
        float diameter = state.线径倍率() * (selected ? 1.9f : 1);
        int color = selected ? 0xd4faff : 色彩(p);
        float seconds = (float) time / 20;
        if (frame.悬浮() > 0 && p.getData(ModCapabilities.丝线显现).操纵中()) {
            int side = p.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
            var bundle = mount.悬浮();
            var tip = bundle.绘制(stack, buffers, view, frame.悬浮(), side, color, diameter);
            if (end != null && state.手持())
                连线(p, stack, buffers, view, cast, pivots, diameter, tip, end, seconds, color, taut, (float) frame.悬浮());
        }
        if (end == null) return;
        if (!state.手持()) {
            牵引丝线.沿路径(stack, buffers, view, pivots, root, end, seconds, color, 1, diameter);
        } else {
            for (int side = -1; side <= 1; side += 2) {
                if (frame.手臂(side) <= 0) continue;
                var wrist = mount.出线点(side, event.getProjectionMatrix(), pivots.isEmpty() ? end : pivots.getFirst());
                连线(p, stack, buffers, view, cast, pivots, diameter, wrist, end, seconds, color, taut, (float) frame.手臂(side));
            }
        }
        if (cast.进度() < 1) return;
        var tip = end.subtract(view);
        stack.pushPose();
        try {
            stack.translate(tip.x, tip.y, tip.z);
            if (target instanceof ItemEntity) 牵引丝线.wind(stack, buffers, cast.缠绕(), taut, color, seconds);
            牵引光丝.contact(stack, buffers, new Vector3f(), seconds, selected ? 1 : .7f, color);
        } finally { stack.popPose(); }
    }

    private static void 连线(Player p, PoseStack stack, MultiBufferSource buffers, Vec3 view, 出线轨迹.帧 cast, List<Vec3> pivots, float diameter,
                           Vec3 start, Vec3 end, float time, int color, float tension, float gain) {
        // 骨骼手位与服务端眼位有偏差。只补手到首个支点的一跨，保留后续绕障和受力弧。
        var first = pivots.isEmpty() ? end : pivots.getFirst();
        var world = new 方块碰撞(p);
        if (world.首个(start, first).isPresent()) {
            var prefix = 绕线路径.求解(start, first, List.of(), world).orElse(null);
            if (prefix == null) return;
            var path = new java.util.ArrayList<>(prefix);
            path.addAll(pivots);
            pivots = path;
        }
        if (cast.进度() <= 0) return;
        if (cast.进度() < 1) {
            if (pivots.isEmpty()) end = start.lerp(end,cast.进度());
            else {
                var points = new java.util.ArrayList<Vec3>();
                points.add(start);
                points.addAll(pivots);
                points.add(end);
                var arc = new 弧长路径(points);
                var visible = arc.截取(0,arc.长度()*cast.进度());
                if (visible.size() < 2) return;
                end = visible.getLast();
                pivots = visible.subList(1,visible.size()-1);
            }
            牵引光丝.contact(stack,buffers,end.subtract(view).toVector3f(),time,gain,color);
        }
        tension *= cast.缠绕();
        if (!pivots.isEmpty()) {
            牵引丝线.沿路径(stack, buffers, view, pivots, start, end, time, color, gain, diameter);
            return;
        }
        var pos = end.subtract(view);
        stack.pushPose();
        try {
            stack.translate(pos.x, pos.y, pos.z);
            牵引丝线.draw(stack, buffers, start.subtract(end).toVector3f(), time, tension, color, gain, diameter);
        } finally { stack.popPose(); }
    }
}
