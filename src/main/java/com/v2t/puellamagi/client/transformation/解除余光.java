package com.v2t.puellamagi.client.transformation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.client.transformation.effect.辉光;
import com.v2t.puellamagi.client.transformation.model.玩家姿态;
import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.WeakHashMap;

/** 只保存旧外观的短暂残影。它没有变身能力、镜头或保护，也不写回玩家数据。 */
public record 解除余光(ResourceLocation model,long start,float initialHeight) {
    static final int DURATION=24;
    private static final WeakHashMap<Player,解除余光> active=new WeakHashMap<>();

    public static void 同步(Player player,ResourceLocation previous,变身演出.时间轴 show,boolean transformed) {
        if (transformed) {
            active.remove(player);
            return;
        }
        if (previous==null || !player.isAlive() || 外观目录.获取(previous)==null) return;
        long now=player.level().getGameTime();
        float height=角色骨架.STAGE+2;
        var scene=外观目录.场景(previous);
        if (show!=null && scene!=null)
            height=Math.min(height,scene.sweep.at(scene.time(show.进度(now,0)),1));
        if (height>0) active.put(player,new 解除余光(previous,now,height));
    }

    static 解除余光 current(Player player) {
        var effect=active.get(player);
        if (effect==null) return null;
        long age=player.level().getGameTime()-effect.start;
        if (age>=0 && age<DURATION && player.isAlive()) return effect;
        active.remove(player);
        return null;
    }

    void firstPerson(AbstractClientPlayer player) {
        long age=player.level().getGameTime()-start;
        if (age>=DURATION*.8f) return;
        // 用世界粒子留下运动轨迹，手臂、持物和交互均交回原版。
        var eye=player.getEyePosition();
        var forward=player.getLookAngle();
        var right=forward.cross(new net.minecraft.world.phys.Vec3(0,1,0)).normalize();
        for (int side:new int[]{-1,1}) {
            var point=eye.add(forward.scale(.78)).add(right.scale(side*(.38+.18*Math.sin(age*2.4+side))));
            var spark=net.minecraft.client.Minecraft.getInstance().particleEngine.createParticle(
                    net.minecraft.core.particles.ParticleTypes.END_ROD,
                    point.x,point.y-.1-.34*age/DURATION,point.z,side*right.x*.016,.028,side*right.z*.016);
            if (spark!=null) {
                spark.scale(.22f);
                spark.setLifetime(4);
                spark.setColor(.85f,.69f,1);
            }
        }
    }

    static void clear() { active.clear(); }

    float height(float progress) {
        float t=Math.clamp(progress/.84f,0,1);
        return Mth.lerp(t*t*(3-2*t),initialHeight,-2f);
    }

    void draw(AbstractClientPlayer p,角色骨架 actor,PoseStack stack,MultiBufferSource buffers,int light,float partial) {
        float progress=Math.clamp((p.level().getGameTime()-start+partial)/DURATION,0,1);
        float cut=height(progress);
        var original=外观目录.原版(p.getSkin().model()==PlayerSkin.Model.SLIM);
        boolean hands=cut>角色骨架.STAGE*.4f;
        actor.drawPose(p,stack,buffers,light,new 玩家姿态(p,partial,null,0,actor.gait),cut,false,hands);
        original.drawPose(p,stack,buffers,light,new 玩家姿态(p,partial,null,0,original.gait),cut,true,!hands);

        var glow=new 辉光(stack,buffers,progress*DURATION/20f);
        float power=Math.clamp(Math.min(progress*10,(.86f-progress)*9),0,1);
        // 重叠的碎光沿交界散开，避免整片光幕在侧面形成直角。
        for(int i=0;i<72;i++) {
            float angle=i*2.4f+progress*1.4f;
            float radius=8+2*Mth.sin(i*1.7f);
            float pulse=.5f+.5f*Mth.cos(i+progress*28);
            glow.diamond(radius*Mth.cos(angle),cut+1.3f*Mth.sin(i*3.3f+progress*16),
                    radius*Mth.sin(angle),.75f+pulse*.95f,power*(.42f+.52f*pulse));
        }
        for(int i=0;i<156;i++) {
            float born=.78f*i/156;
            float age=(progress-born)/.22f;
            if (age<0 || age>=1) continue;
            float a=i*2.4f+age*.55f;
            float r=6+4*Mth.sin(i*.73f)+age*9;
            float f=Mth.sin(age*Mth.PI);
            glow.diamond(r*Mth.cos(a),height(born)+age*(5+4*Mth.cos(i)),r*Mth.sin(a),
                    (.58f+.3f*Mth.cos(i*1.7f))*f,f);
        }
    }
}
