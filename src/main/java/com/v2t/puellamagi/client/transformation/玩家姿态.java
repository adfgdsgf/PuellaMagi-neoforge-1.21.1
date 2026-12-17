package com.v2t.puellamagi.client.transformation;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static com.v2t.puellamagi.client.transformation.骨骼动作.动作;

/** 一帧只读取一次玩家状态。以移动相位驱动两套动作，切换速度时保持同一只脚着地。 */
public final class 玩家姿态 {
    public enum 模式 { idle, walk, run }
    record 步态(动作 walk,动作 run) {
        static 步态 parse(JsonObject file) {
            var clips=file.getAsJsonObject("animations");
            return new 步态(骨骼动作.parse(clips.getAsJsonObject("walk")),骨骼动作.parse(clips.getAsJsonObject("run")));
        }
        static 步态 load(String key) {
            if (!key.matches("[a-z0-9_-]+")) return null;
            var id=变身演出.id("transformation/"+key+".animation.json");
            try (var in=Minecraft.getInstance().getResourceManager().openAsReader(id)) {
                return parse(JsonParser.parseReader(in).getAsJsonObject());
            } catch (Exception ex) {
                PuellaMagi.LOGGER.warn("无法读取移动动作 {}",id,ex);
                return null;
            }
        }
    }

    private final float blend,time,age,phase,speed,yaw,pitch,attack,runWeight;
    private final boolean crouch,left;
    private final 动作 show;
    private final 步态 gait;

    玩家姿态(AbstractClientPlayer p,float partial,动作 show,float time,步态 gait) {
        this.show=show;
        this.gait=gait;
        this.time=time;
        blend=show==null?1:Math.clamp(1-(show.duration()-time)/.35f,0f,1f);
        age=p.tickCount+partial;
        phase=p.walkAnimation.position(partial)*.6662f/Mth.TWO_PI;
        speed=Math.clamp(p.walkAnimation.speed(partial),0f,1f);
        runWeight=p.isSprinting()?Math.clamp(speed*2,0f,1f):0;
        yaw=Mth.wrapDegrees(Mth.rotLerp(partial,p.yHeadRotO,p.yHeadRot)-Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot));
        pitch=p.getViewXRot(partial);
        crouch=p.isCrouching();
        left=p.getMainArm()==HumanoidArm.LEFT;
        attack=p.swinging?95*Mth.sin(p.getAttackAnim(partial)*Mth.PI):0;
    }

    玩家姿态(步态 gait,float age,模式 mode) {
        this.gait=gait;
        this.age=age;
        show=null;
        time=attack=yaw=pitch=0;
        left=crouch=false;
        blend=1;
        speed=mode==模式.idle ? 0 : 1;
        runWeight=mode==模式.run ? 1 : 0;
        float duration=gait==null ? 1 : (runWeight>0?gait.run:gait.walk).duration();
        phase=age/(duration*20);
    }

    private Vector3f channel(String bone,String key,float base,float units) {
        var result=new Vector3f(base);
        if (show!=null) {
            var value=show.sample(bone,key,time);
            if (value!=null) result.lerp(value.mul(units),1-blend);
        }
        if (gait!=null && blend*speed>0) {
            add(result,gait.walk,bone,key,base,1-runWeight);
            add(result,gait.run,bone,key,base,runWeight);
        }
        return result;
    }

    private void add(Vector3f result,动作 clip,String bone,String key,float base,float weight) {
        if (weight<=0) return;
        var v=clip.sample(bone,key,(phase-Mth.floor(phase))*clip.duration());
        if (v!=null) result.add(v.sub(base,base,base).mul(weight*speed*blend));
    }

    void apply(角色骨架.骨 bone,Matrix4f matrix,float scale) {
        String key=bone.name();
        var rot=channel(key,"rotation",0,1).add(bone.rest());
        var offset=channel(key,"position",0,1/scale);
        var size=channel(key,"scale",1,1);
        float swing=gait==null ? Mth.cos(phase*Mth.TWO_PI)*speed*65 : 0;
        switch(key) {
            case "Head" -> { rot.y+=yaw*blend; rot.x-=pitch*blend; }
            case "LeftArm","RightArm" -> {
                float side=key.equals("LeftArm")?1:-1;
                rot.x+=blend*(side*swing+((side>0)==left?attack:0));
                rot.z+=side*(2+1.6f*Mth.cos(age*.09f))*blend;
            }
            case "LeftLeg" -> rot.x-=swing*blend;
            case "RightLeg" -> rot.x+=swing*blend;
            case "UpBody" -> { if (crouch) rot.x-=25*blend; }
            case "Eyelid" -> { if (show==null && age%82<3) size.zero(); }
        }
        var pivot=bone.pivot();
        matrix.translate(offset).translate(pivot).rotateZYX(rot.z*Mth.DEG_TO_RAD,rot.y*Mth.DEG_TO_RAD,rot.x*Mth.DEG_TO_RAD)
                .scale(size).translate(-pivot.x,-pivot.y,-pivot.z);
    }
}
