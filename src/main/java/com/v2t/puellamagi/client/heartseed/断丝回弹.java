package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.transformation.effect.牵引光丝;
import com.v2t.puellamagi.system.heartseed.weave.丝线快照;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

/** 物理已经释放。等客户端插值到碰撞帧后，定格断点，两股残线分别沿各自原路回弹。 */
public final class 断丝回弹 {
    private static final WeakHashMap<Player, List<断丝回弹>> 播放中 = new WeakHashMap<>();
    private static final int 回缩刻数 = 6;
    private final 丝线快照 状态;
    private final int 收到, 受力体;
    private 断丝轨迹 轨迹;
    private double 开始;

    private 断丝回弹(丝线快照 state, int tick, int target) {
        状态 = state;
        收到 = tick;
        受力体 = target;
    }

    public static void 触发(int owner, 丝线快照 state, int target) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(owner) instanceof Player p)
            播放中.computeIfAbsent(p,k -> new ArrayList<>()).add(new 断丝回弹(state, p.tickCount, target));
    }

    public static void 击断(int owner, List<Vec3> path, double distance, int strands) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(owner) instanceof Player p) || path.size() < 2) return;
        var snap = new 断丝回弹(丝线快照.准备.并股(strands),p.tickCount,0);
        snap.轨迹 = 断丝轨迹.切开(path.getFirst(),path.getLast(),path.subList(1,path.size()-1),distance);
        snap.开始 = p.tickCount;
        播放中.computeIfAbsent(p,k -> new ArrayList<>()).add(snap);
    }

    static boolean 存在(Player p) {
        return 播放中.containsKey(p);
    }

    static void 绘制(MultiBufferSource buffers, Player p, RenderLevelStageEvent event) {
        var motion = 播放中.get(p);
        if (motion == null) return;
        motion.removeIf(shot -> !shot.推进(buffers,p,event));
        if (motion.isEmpty()) 播放中.remove(p);
    }

    private boolean 推进(MultiBufferSource buffers, Player p, RenderLevelStageEvent event) {
        var camera = event.getCamera();
        float partial = camera.getPartialTickTime();
        double now = p.tickCount + partial;
        if (now - 收到 > 丝线贴合.插值上限 + 回缩刻数) return false;
        var view = camera.getPosition();
        var stack = event.getPoseStack();
        float time = (float) now / 20;
        int color = 丝线光绘.色彩(p);
        if (轨迹 == null) {
            var end = 状态.固定点().orElse(null);
            if (end == null) {
                var target = p.level().getEntity(状态.目标实体());
                if (target == null) return false;
                end = target.getPosition(partial).add(0, target.getBbHeight() * .5, 0);
            }
            var root = 状态.线根().orElseGet(() -> {
                var pose = 丝线手位.读取(p);
                return new 丝线挂点(p, pose.方向(), pose.悬浮()).位置(camera, partial);
            });
            var path = 丝线贴合.末帧(p, 状态, root, end, partial);
            double cut = path.受力里程(受力体);
            if (受力体 != 0 && cut < 0 && now - 收到 < 丝线贴合.插值上限 && p.level().getEntity(受力体) != null) {
                丝线光绘.连线(stack, buffers, view, path.支点(), 状态.线径倍率(), root, end, time, color, 1, 1);
                return true;
            }
            轨迹 = 断丝轨迹.切开(root, end, path.支点(), cut);
            开始 = now;
        }
        float t = (float) ((now - 开始) / 回缩刻数);
        if (t >= 1) return false;
        float remaining = (1 - t) * (1 - t);
        for (int i = 0; i < 2; i++) {
            var path = 轨迹.片段(i == 1, remaining);
            if (path.size() < 2) continue;
            var tip = path.getLast();
            丝线光绘.连线(stack, buffers, view, path.subList(1, path.size() - 1), 状态.线径倍率(),
                    path.getFirst(), tip, time, color, 1 - t, 1 - t);
            var offset = tip.subtract(view);
            stack.pushPose();
            try {
                stack.translate(offset.x, offset.y, offset.z);
                牵引光丝.contact(stack, buffers, new Vector3f(), time, remaining, color);
            } finally { stack.popPose(); }
        }
        return true;
    }
}
