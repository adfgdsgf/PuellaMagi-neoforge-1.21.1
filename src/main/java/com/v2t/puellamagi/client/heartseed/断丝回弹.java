package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.rope.断裂运动;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.client.transformation.effect.牵引光丝;
import com.v2t.puellamagi.foundation.client.render.牵引丝线;
import com.v2t.puellamagi.foundation.rope.松弛线;
import com.v2t.puellamagi.system.heartseed.weave.垂线快照;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.weave.悬丝;
import com.v2t.puellamagi.system.heartseed.weave.环绕图;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** 本地积分环绕断口和完全脱落的材料。可选中的连线残段读取服务端材料帧。 */
public final class 断丝回弹 {
    private static final WeakHashMap<Player,断丝回弹> 播放中 = new WeakHashMap<>();
    private static final int 消散刻数 = 10, 最长下落 = 60, 补算上限 = 24, 断口余辉 = 5;
    private final List<运动> 脱落 = new ArrayList<>();
    private List<运动> 挂住 = List.of();
    private 悬丝.集合 环绕 = 悬丝.集合.空;

    private 断丝回弹() {}

    public static void 脱落(int owner, List<悬丝.落段> paths, int strands, 断裂运动 velocity) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(owner) instanceof Player p)) return;
        var cache = 播放中.computeIfAbsent(p,k -> new 断丝回弹());
        for (var part : paths) cache.脱落.add(new 运动(part.路径(),Double.POSITIVE_INFINITY,null,
                part.双断口() ? 松弛线.首端.断口 : 松弛线.首端.自由,strands,level.getGameTime(),velocity));
    }

    static boolean 存在(Player p) {
        return 播放中.containsKey(p) || p.hasData(模组附件.连线悬丝) || p.hasData(模组附件.环绕悬丝);
    }

    static void 绘制(MultiBufferSource buffers, Player p, RenderLevelStageEvent event,垂线快照.标识 selected) {
        if (!存在(p)) return;
        垂线光绘.绘制(buffers,p,event,p.getExistingData(模组附件.连线悬丝).orElse(垂线快照.空),selected);
        if(!播放中.containsKey(p) && !p.hasData(模组附件.环绕悬丝)) return;
        var cache = 播放中.computeIfAbsent(p,k -> new 断丝回弹());
        cache.同步(p.getExistingData(模组附件.环绕悬丝).orElse(悬丝.集合.空));
        cache.脱落.removeIf(line -> p.level().getGameTime() - line.消散开始 >= 消散刻数);
        if (cache.脱落.isEmpty() && cache.挂住.isEmpty()) {
            播放中.remove(p);
            return;
        }
        var world = new 方块碰撞(p).包含(p.getBoundingBox());
        for (var line : cache.挂住) line.绘制(buffers,p,event,world);
        for (var line : cache.脱落) line.绘制(buffers,p,event,world);
    }

    private void 同步(悬丝.集合 wrap) {
        if(环绕==wrap) return;
        Map<悬丝,java.util.ArrayDeque<运动>> old = new HashMap<>();
        int i=0;
        for(var tail:环绕.各段()) old.computeIfAbsent(tail,k -> new java.util.ArrayDeque<>()).add(挂住.get(i++));
        var next=new ArrayList<运动>();
        for(var tail:wrap.各段()) {
            var queue=old.get(tail);
            next.add(queue!=null && !queue.isEmpty() ? queue.removeFirst()
                    : new 运动(tail.初形(),tail.线长(),tail.固定(),松弛线.首端.挂点,tail.股数(),tail.起始刻(),tail.初速()));
        }
        挂住=next;
        环绕=wrap;
    }

    private static final class 运动 {
        final 松弛线 线;
        final 悬丝.挂点 固定;
        final 松弛线.首端 首端;
        final float 线径;
        final long 开始;
        long 上刻, 消散开始;

        运动(List<Vec3> points,double length,悬丝.挂点 anchor,松弛线.首端 start,int strands,long now,断裂运动 velocity) {
            固定 = anchor;
            首端 = start;
            线径 = (float)Math.sqrt(strands);
            double radius = com.v2t.puellamagi.core.config.心之种配置.丝线半径.get() * 线径;
            线 = new 松弛线(points,length,start,velocity,radius);
            消散开始 = now + 最长下落;
            开始 = 上刻 = now;
        }

        private Vec3 位置(Player p,float t) {
            double yaw=Math.toRadians(Mth.rotLerp(t,p.yBodyRotO,p.yBodyRot));
            return 固定.贴身位置(p.getPosition(t),环绕图.半径(p),p.getBbHeight(),yaw);
        }

        void 绘制(MultiBufferSource buffers,Player p,RenderLevelStageEvent event,碰撞场景 world) {
            var camera = event.getCamera();
            float t = camera.getPartialTickTime();
            long now = p.level().getGameTime();
            var anchor=固定==null ? null : 位置(p,1);
            if(固定!=null && anchor==null) return;
            线.定位(anchor,world);
            上刻 = Math.max(上刻,now-补算上限);
            while (上刻<now) {
                线.推进(anchor,world);
                上刻++;
                if (线.已触地()) 消散开始 = Math.min(消散开始,上刻);
            }
            var visible=固定 == null ? null : 位置(p,t);
            var path = 线.插值(t,visible,world);
            float age = Math.max(0,now-开始+t);
            float gain = 固定 == null ? Mth.clamp(1-(now-消散开始+t)/消散刻数,0,1) : .85f;
            if (camera.getEntity()==p && !camera.isDetached()) gain *= .48f;
            float seconds = (p.tickCount+t)/20;
            int color = 丝线光绘.色彩(p);
            var view = camera.getPosition();
            牵引丝线.垂线(event.getPoseStack(),buffers,view,path,seconds,color,gain,线径,固定==null);
            if (age < 断口余辉) {
                float light = gain*(1-age/断口余辉);
                牵引光丝.contact(event.getPoseStack(),buffers,path.getLast().subtract(view).toVector3f(),seconds,light,color);
                if (首端 == 松弛线.首端.断口)
                    牵引光丝.contact(event.getPoseStack(),buffers,path.getFirst().subtract(view).toVector3f(),seconds,light,color);
            }
        }
    }
}
