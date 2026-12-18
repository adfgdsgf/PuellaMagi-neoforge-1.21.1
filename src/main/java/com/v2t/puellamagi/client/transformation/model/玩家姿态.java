package com.v2t.puellamagi.client.transformation.model;

import com.v2t.puellamagi.client.animation.手臂动画;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.v2t.puellamagi.魔法少女模组;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static com.v2t.puellamagi.client.transformation.model.骨骼动作.动作;

/** 一帧只读取一次玩家状态。以移动相位驱动两套动作，切换速度时保持同一只脚着地。 */
public final class 玩家姿态 {
    public enum 模式 { idle, walk, run }
    public record 步态(动作 walk,动作 run,动作 ambient,boolean runInFlight,悬物动作 suspension) {
        static 步态 parse(JsonObject file) {
            var clips=file.getAsJsonObject("animations");
            return new 步态(骨骼动作.parse(clips.getAsJsonObject("walk")),骨骼动作.parse(clips.getAsJsonObject("run")),
                    clips.has("ambient")?骨骼动作.parse(clips.getAsJsonObject("ambient")):null,
                    file.has("puellamagi:run_in_flight") && file.get("puellamagi:run_in_flight").getAsBoolean(),
                    悬物动作.parse(file.getAsJsonObject("puellamagi:suspension")));
        }
        public static 步态 load(String key) {
            if (!key.matches("[a-z0-9_-]+")) return null;
            var id=变身演出.id(变身演出.外观.gait(key));
            try (var in=Minecraft.getInstance().getResourceManager().openAsReader(id)) {
                return parse(JsonParser.parseReader(in).getAsJsonObject());
            } catch (Exception ex) {
                魔法少女模组.LOGGER.warn("无法读取移动动作 {}",id,ex);
                return null;
            }
        }
    }

    /** 步态由游戏刻推进，每个玩家独立计时。渲染多次只做插值。 */
    static final class 步伐 {
        private static final float TRANSITION_TICKS=4;
        private int lastTick=Integer.MIN_VALUE;
        private float phase,step,run,previousRun;
        void advance(int tick,float movement,boolean sprint,步态 gait) {
            if (tick==lastTick) return;
            if (lastTick!=tick-1) {
                run=sprint?1:0;
                phase=0;
            } else phase=(phase+step)%1;
            lastTick=tick;
            previousRun=run;
            float transition = gait.runInFlight ? 2 * TRANSITION_TICKS : TRANSITION_TICKS;
            run = Mth.approach(run, sprint ? 1 : 0, 1f / transition);
            // 悬浮不占用步点，落地后由原有的步行相位接续。
            float duration = gait.runInFlight ? gait.walk.duration()
                    : Mth.lerp((previousRun+run)*.5f,gait.walk.duration(),gait.run.duration());
            step=movement/(20*duration);
        }
        float position(float partial) { return phase+partial*step; }
        float sprint(float partial) { return Mth.lerp(partial,previousRun,run); }
    }
    private static final java.util.Map<AbstractClientPlayer,步伐> strides=new java.util.WeakHashMap<>();

    private final float blend,time,age,phase,speed,yaw,pitch,attack,runWeight;
    private final boolean crouch,left;
    private final 手臂动画.肩姿 gesture;
    private final 动作 show;
    private final 步态 gait;
    private final 悬物动作.帧 leftControl, rightControl;
    悬物动作.帧 control(boolean left) { return left ? leftControl : rightControl; }

    public 玩家姿态(AbstractClientPlayer p,float partial,动作 show,float time,步态 gait) {
        this.show=show;
        this.gait=gait;
        this.time=time;
        blend=blend(show,time);
        age=p.tickCount+partial;
        boolean projected = gait != null && gait.suspension != null && show == null;
        leftControl = projected ? 悬物动作.sample(p, true, partial) : null;
        rightControl = projected ? 悬物动作.sample(p, false, partial) : null;
        if (gait==null) {
            phase=p.walkAnimation.position(partial)*.6662f/Mth.TWO_PI;
            speed=Math.clamp(p.walkAnimation.speed(partial),0f,1f);
            runWeight=0;
        } else {
            var stride=strides.computeIfAbsent(p,key->new 步伐());
            boolean flying=gait.runInFlight && (p.getAbilities().flying || p.isFallFlying());
            stride.advance(p.tickCount,intensity(p.walkAnimation.speed(1)),flying || p.isSprinting(),gait);
            phase=stride.position(partial);
            speed=intensity(p.walkAnimation.speed(partial));
            runWeight=stride.sprint(partial);
        }
        yaw=Mth.wrapDegrees(Mth.rotLerp(partial,p.yHeadRotO,p.yHeadRot)-Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot));
        pitch=p.getViewXRot(partial);
        gesture=show==null ? 手臂动画.姿态(p,yaw,pitch) : null;
        crouch=p.isCrouching();
        left = 悬物动作.isLeft(p, p.swingingArm == null ? InteractionHand.MAIN_HAND : p.swingingArm);
        boolean directing = projected && p.swingingArm != null && !p.getItemInHand(p.swingingArm).isEmpty();
        attack = p.swinging && !directing ? 95 * Mth.sin(p.getAttackAnim(partial)*Mth.PI) : 0;
    }

    private static float blend(动作 show,float time) {
        return show==null?1:Math.clamp(1-(show.duration()-time)/.35f,0f,1f);
    }

    private static float intensity(float movement) {
        float v=Math.clamp(movement,0,1);
        return v*v*(3-2*v);
    }

    public 玩家姿态(步态 gait,float age,模式 mode) {
        this(gait,age,mode,null,0);
    }

    public 玩家姿态(步态 gait,float age,模式 mode,动作 show,float time) {
        this.gait=gait;
        this.age=age;
        gesture=null;
        leftControl=rightControl=null;
        this.show=show;
        this.time=time;
        attack=yaw=pitch=0;
        left=crouch=false;
        blend=blend(show,time);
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
        if (gait!=null && blend>0) {
            // 自然动作独立于步点，停步后仍会延续。步态只贡献与落脚同步的部分。
            if (gait.ambient!=null)
                add(result,gait.ambient,bone,key,base,age/(20*gait.ambient.duration()),1);
            add(result,gait.walk,bone,key,base,phase,speed*(1-runWeight));
            // 疾跑和飞行共用悬浮轨道。按时间采样，停在空中或变速时都不会踩步。
            float cycle = gait.runInFlight ? age / (20 * gait.run.duration()) : phase;
            float weight = gait.runInFlight ? runWeight : speed * runWeight;
            add(result, gait.run, bone, key, base, cycle, weight);
        }
        return result;
    }

    private void add(Vector3f result,动作 clip,String bone,String key,float base,float cycle,float weight) {
        if (weight<=0) return;
        var v=clip.sample(bone,key,(cycle-Mth.floor(cycle))*clip.duration());
        if (v!=null) result.add(v.sub(base,base,base).mul(weight*blend));
    }

    void apply(角色骨架.骨 bone,Matrix4f matrix,float scale,boolean holding) {
        String key=bone.name();
        var rot=holding?new Vector3f(bone.grip().rotation()):channel(key,"rotation",0,1).add(bone.rest());
        var offset=channel(key,"position",0,1/scale);
        var size=channel(key,"scale",1,1);
        float swing=gait==null ? Mth.cos(phase*Mth.TWO_PI)*speed*65 : 0;
        switch(key) {
            case "Head" -> { rot.y+=yaw*blend; rot.x-=pitch*blend; }
            case "LeftArm","RightArm" -> {
                float side=key.equals("LeftArm")?1:-1;
                rot.x+=blend*(side*swing+((side>0)==left?attack:0));
                if (gait==null || gait.ambient==null || !gait.ambient.tracks().containsKey(key))
                    rot.z+=side*(2+1.6f*Mth.cos(age*.09f))*blend*(gait==null?1:1-speed);
            }
            case "LeftLeg" -> rot.x-=swing*blend;
            case "RightLeg" -> rot.x+=swing*blend;
            case "UpBody" -> { if (crouch) rot.x-=25*blend; }
            case "Eyelid" -> { if (show==null && age%82<3) size.zero(); }
        }
        if (leftControl != null && gait.suspension.gesture().tracks().containsKey(key)) {
            var hand = control(key.startsWith("Left"));
            var target = gait.suspension.gesture().sample(key, "rotation", runWeight);
            if (target != null) {
                if (key.endsWith("Arm")) {
                    target.x += .85f * hand.sway(gait.suspension.period()) - pitch * .75f;
                }
                rot.lerp(target, hand.gesture());
                offset.mul(1 - hand.gesture());
            }
        }
        if (gesture!=null && (key.equals("LeftArm") || key.equals("RightArm")))
            gesture.混合(rot,key.equals("LeftArm"));
        var pivot=bone.pivot();
        matrix.translate(offset).translate(pivot).rotateZYX(rot.z*Mth.DEG_TO_RAD,rot.y*Mth.DEG_TO_RAD,rot.x*Mth.DEG_TO_RAD)
                .scale(size).translate(-pivot.x,-pivot.y,-pivot.z);
    }
}
