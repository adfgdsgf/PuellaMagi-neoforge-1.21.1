package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.transformation.effect.辉光;
import com.v2t.puellamagi.foundation.client.render.牵引丝线;
import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import com.v2t.puellamagi.foundation.geometry.表面坐标;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.weave.垂线快照;
import com.v2t.puellamagi.system.heartseed.weave.材料帧;
import com.v2t.puellamagi.system.heartseed.weave.悬丝;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import java.util.ArrayList;
import java.util.List;

/** 客户端只插值服务端已结算的残段。断口保留可见截面，沿用和完整线相同的选中颜色。 */
final class 垂线光绘 {
    private 垂线光绘() {}

    static void 绘制(MultiBufferSource buffers,Player p,RenderLevelStageEvent event,垂线快照 tails,垂线快照.标识 selected) {
        丝线贴合.保留垂线(p,tails);
        var camera=event.getCamera();
        float partial=camera.getPartialTickTime();
        float seconds=(p.tickCount+partial)/20;
        var view=camera.getPosition();
        for(var tail:tails.各段()) {
            var sample=丝线贴合.采样(p,tail,partial);
            var path=贴合(p,event,tail,sample.点());
            if(path.size()<2) continue;
            boolean chosen=tail.来源().equals(selected);
            int color=chosen ? 0xd4faff : 丝线光绘.色彩(p);
            float width=(float)Math.sqrt(tail.股数())*(chosen ? 1.9f : 1);
            boolean hand=tail.固定().类型值()==悬丝.类型.手持;
            牵引丝线.沿路径(event.getPoseStack(),buffers,view,path.subList(1,path.size()-1),
                    path.getFirst(),path.getLast(),seconds,color,chosen ? 1 : .76f,width,
                    hand ? 牵引丝线.端点.引出 : 牵引丝线.端点.固定);
            var tip=path.getLast().subtract(view).toVector3f();
            var out=buffers.getBuffer(RenderType.lightning());
            var glow=new 辉光(event.getPoseStack(),out,seconds,color);
            float size=(float)tail.半径();
            glow.diamond(tip.x,tip.y,tip.z,size,chosen ? .65f : .26f);
            new 辉光(event.getPoseStack(),out,seconds,0xe4fbff).diamond(tip.x,tip.y,tip.z,size*.55f,chosen ? 1 : .7f);
        }
    }

    private static List<Vec3> 贴合(Player p,RenderLevelStageEvent event,垂线快照.残段 tail,List<Vec3> points) {
        var camera=event.getCamera();
        float t=camera.getPartialTickTime();
        var anchor=tail.固定();
        var start=points.getFirst();
        if(anchor.类型值()==悬丝.类型.手持) {
            var pose=丝线手位.读取(p);
            var frame=丝线挂点.取景(p,camera,t);
            start=pose.悬浮() ? frame.悬浮(camera).出口(pose.方向(),丝线过渡.尾部(p))
                    : frame.出线点(pose.方向(),event.getProjectionMatrix(),points.get(1));
        } else if(anchor.类型值()==悬丝.类型.实体) {
            var entity=p.level().getEntity(anchor.实体号());
            if(entity==null) return List.of();
            start=表面坐标.位置(entity,anchor.位置(),t);
        }
        var world=new 方块碰撞(p);
        var inside=材料帧.接续(points.getFirst(),points.subList(1,points.size()-1),points.getLast(),start,points.getLast(),world);
        var space=new 滑移碰撞(world,tail.半径());
        var path=new ArrayList<Vec3>(points.size());
        path.add(start);
        for(int i=1;i<points.size();i++) {
            var prev=path.getLast();
            var point=space.出口(i==points.size()-1 ? points.getLast() : inside.get(i-1));
            path.add(space.滑动(prev,point));
        }
        return path;
    }
}
