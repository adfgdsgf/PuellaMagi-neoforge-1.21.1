package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.client.input.指向输入;
import com.v2t.puellamagi.client.transformation.effect.牵引光丝;
import com.v2t.puellamagi.client.transformation.effect.辉光;
import com.v2t.puellamagi.client.transformation.外观目录;
import com.v2t.puellamagi.client.选中目标追踪器;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.client.render.出线轨迹;
import com.v2t.puellamagi.foundation.client.render.并行线束;
import com.v2t.puellamagi.foundation.client.render.牵引丝线;
import com.v2t.puellamagi.foundation.rope.弧长路径;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.weave.线端场景;
import com.v2t.puellamagi.system.heartseed.weave.材料帧;
import com.v2t.puellamagi.system.heartseed.weave.线组快照;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 只解析挂点、折线和松紧。每段交给拾取和悬物使用的同一绘制器。 */
public final class 丝线光绘 {
    private 丝线光绘() {}
    static int 色彩(Player p) {
        var actor = 外观目录.获取(p.getData(模组附件.变身能力).获取模型());
        return 魔力底色.读取(p).原配(actor != null && actor.gait != null && actor.gait.suspension() != null
                ? actor.gait.suspension().color() : 0x77cfff);
    }

    static boolean 可见(Player p) {
        return 玩家可见(p) && p.getExistingData(模组附件.丝线显现)
                .map(线组快照::操纵中).orElse(false);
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
        for (var player : com.v2t.puellamagi.system.magic.魔力表面.显示来源(mc.level)) {
            boolean active = player.hasData(模组附件.丝线显现);
            if (!active) 丝线贴合.清除(player);
            if (!active || !player.getData(模组附件.丝线显现).操纵中()) {
                丝线过渡.清除(player);
                丝线挂点.清除(player);
            }
            if (!玩家可见(player)) continue;
            var wrap = player.getExistingData(模组附件.环绕显现).orElse(环绕线组.空);
            if (!active && wrap.各笔().isEmpty() && !断丝回弹.存在(player)) continue;
            var tails = player.getExistingData(模组附件.环绕悬丝).orElse(悬丝.集合.空);
            if (!wrap.各笔().isEmpty() || !tails.各段().isEmpty()) 贴身(buffer,player,event,wrap,tails);
            var selection=牵引选取.命中.无;
            if (active) {
                var group = player.getData(模组附件.丝线显现);
                丝线贴合.保留(player,group);
                int selected = 0;
                if (player == mc.player && mc.getCameraEntity() == player && mc.screen == null && group.操纵中()) {
                    selection = 选中目标追踪器.视线()
                            .map(ray -> 牵引选取.高亮(player,group,ray)).orElse(牵引选取.命中.无);
                    selected=selection.编号();
                    int drag = 指向输入.正在拖动(
                            丝线技能.INSTANCE.获取ID());
                    if (selected == 0) selected = drag;
                }
                牵引(buffer,player,event,group,selected);
            }
            断丝回弹.绘制(buffer, player, event,selection.残段());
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
                    path.getFirst(),path.getLast(),seconds,color,local ? .34f : 1,1,牵引丝线.端点.固定);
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

    private record 线路(Vec3 起点, List<Vec3> 支点, Vec3 终点, boolean 手持, 线端场景 附着, boolean 材料) {
        Vec3 首点() { return 支点.isEmpty() ? 终点 : 支点.getFirst(); }
    }
    private record 线身(出线轨迹.帧 发射, float 线径, float 张紧, boolean 选中, boolean 物品) {
        int 颜色(int base) { return 选中 ? 0xd4faff : base; }
        float 绘制线径() { return 线径 * (选中 ? 1.9f : 1); }
    }

    private static void 牵引(MultiBufferSource buffers, Player p, RenderLevelStageEvent event, 线组快照 group, int selected) {
        var camera = event.getCamera();
        if (camera.getEntity() == p && !camera.isDetached() && p.isScoping()) return;
        float partial = camera.getPartialTickTime();
        double time = p.tickCount + partial;
        float seconds = (float) time / 20;
        var stack = event.getPoseStack();
        var view = camera.getPosition();
        int color = 色彩(p);
        var mount = 丝线挂点.取景(p,camera,partial);
        var frame = group.操纵中() ? 丝线过渡.读取(p,time) : 丝线过渡.帧.空;
        var picture = 解析(p,group,selected,partial);
        Vec3 floating = null;
        if (frame.悬浮() > 0) {
            int side = p.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
            var bundle = mount.悬浮(camera);
            var direction = Vec3.ZERO;
            for (var route : picture.线束.keySet()) {
                if (route.手持) direction = direction.add(bundle.引向(side,route.首点()));
            }
            var tail = 丝线过渡.牵向(p,time,direction.scale(1 / Math.max(1,direction.length())),picture.出线);
            floating = bundle.绘制(stack,buffers,view,frame.悬浮(),tail,side,color,group.当前().线径倍率());
        }

        for (var entry : picture.线束.entrySet()) {
            var route = entry.getKey();
            var lines = entry.getValue();
            if (!route.手持) {
                连线(stack,buffers,view,route.起点,route.支点,route.终点,lines,seconds,color,1,false);
                continue;
            }
            if (floating != null)
                手持(p,stack,buffers,view,floating,route,lines,seconds,color,(float)frame.悬浮());
            for (int side = -1; side <= 1; side += 2) {
                if (frame.手臂(side) <= 0) continue;
                var wrist = mount.出线点(side,event.getProjectionMatrix(),route.首点());
                手持(p,stack,buffers,view,wrist,route,lines,seconds,color,(float)frame.手臂(side));
            }
        }
        for (var entry : picture.线头.entrySet()) {
            var tip = entry.getKey().subtract(view);
            var line = entry.getValue();
            int tint = line.颜色(color);
            stack.pushPose();
            try {
                stack.translate(tip.x,tip.y,tip.z);
                if (line.物品) 牵引丝线.wind(stack,buffers,line.发射.缠绕(),line.张紧,tint,seconds);
                牵引光丝.contact(stack,buffers,new Vector3f(),seconds,line.选中 ? 1 : .7f,tint);
            } finally { stack.popPose(); }
        }
    }

    private record 牵引帧(Map<线路,List<线身>> 线束, Map<Vec3,线身> 线头, float 出线) {}

    private static 牵引帧 解析(Player p, 线组快照 group, int selected, float partial) {
        // 以实际接触路径分组。同一目标绕过不同障碍时仍是两条独立路径。
        var routes = new LinkedHashMap<线路,List<线身>>();
        var tips = new LinkedHashMap<Vec3,线身>();
        float progress = 0;
        var terrain = new 方块碰撞(p);
        for (var entry : group.各线()) {
            var state = entry.轨迹();
            var target = state.目标实体() == 0 ? null : p.level().getEntity(state.目标实体());
            var end = state.终点(p,partial).orElse(null);
            if (end == null) continue;
            var root = state.起点(p,partial).orElse(null);
            if (root == null) continue;
            int id = entry.编号();
            var attached=entry.场景(p,partial);
            var world=attached.加入(terrain,root,end);
            var anchors = 丝线贴合.支点(p,id,state,root,end,partial,world);
            var pivots = 绕线路径.补齐(root,end,anchors,world,attached.半径()).orElse(null);
            if (pivots == null) continue;
            double span = 绕线路径.长度(root,end,state.支点());
            double length = entry.松弛长度(p.level().getGameTime()-1+partial,root,end);
            double required = 绕线路径.长度(root,end,pivots);
            float taut = (float)Math.clamp(1 + required - length,0,1);
            var cast = state.手持() ? 丝线贴合.出线(p,id,span,partial) : 出线轨迹.完成;
            if (cast.进度() <= 0) continue;
            if (state.手持()) progress = Math.max(progress,cast.进度());
            var line = new 线身(cast,state.线径倍率(),taut,id == selected,target instanceof ItemEntity);
            var fall = 丝线贴合.垂度采样(p,id,partial,entry.下落(),required,length);
            var inside = entry.展开(root,end,pivots,length,world,fall,丝线贴合.采样(p,id,entry.线形(),partial));
            var route = new 线路(root,inside,end,state.手持(),attached,entry.线形().点().size()>2);
            routes.computeIfAbsent(route,key -> new ArrayList<>()).add(line);
            if (cast.进度() >= 1) tips.merge(end,line,(a,b) -> b.选中 ? b : a);
        }
        return new 牵引帧(routes,tips,progress);
    }

    private static void 手持(Player p, PoseStack stack, MultiBufferSource buffers, Vec3 view, Vec3 start, 线路 route,
                           List<线身> lines, float time, int color, float gain) {
        var pivots = route.支点;
        var end = route.终点;
        var world=route.附着.加入(new 方块碰撞(p),start,end);
        if(route.材料) pivots=材料帧.接续(route.起点,pivots,end,start,end,world);
        pivots=绕线路径.补齐(start,end,pivots,world,route.附着.半径()).orElse(null);
        if(pivots==null) return;
        连线(stack,buffers,view,start,pivots,end,lines,time,color,gain,true);
    }

    private static void 连线(PoseStack stack, MultiBufferSource buffers, Vec3 view, Vec3 start, List<Vec3> pivots,
                           Vec3 end, List<线身> lines, float time, int color, float gain, boolean held) {
        var layout = new 并行线束(lines.size(),牵引丝线.宽度(0,(float)start.distanceTo(end))*6,牵引选取.选线半径);
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            var path = layout.分线(i,view,start,pivots,end);
            单线(stack,buffers,view,line.发射,path,line.绘制线径(),
                    start,end,time,line.颜色(color),gain,held ? 牵引丝线.端点.引出 : 牵引丝线.端点.固定);
        }
    }

    private static void 单线(PoseStack stack, MultiBufferSource buffers, Vec3 view, 出线轨迹.帧 cast, List<Vec3> pivots, float diameter,
                           Vec3 start, Vec3 end, float time, int color, float gain, 牵引丝线.端点 root) {
        if (cast.进度() < 1) {
            if (pivots.isEmpty()) end = start.lerp(end,cast.进度());
            else {
                var points = new ArrayList<Vec3>();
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
        // 实线的松紧已经由材料路径表达，不能再随有无内点切换到另一条装饰弧。
        牵引丝线.沿路径(stack, buffers, view, pivots, start, end, time, color, gain, diameter, root);
    }
}
