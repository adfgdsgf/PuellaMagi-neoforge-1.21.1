package com.v2t.puellamagi.client.transformation;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.client.transformation.background.演出背景;
import com.v2t.puellamagi.client.transformation.effect.时轮特效;
import com.v2t.puellamagi.client.transformation.effect.蓝丝特效;
import com.v2t.puellamagi.client.transformation.model.方块模型;
import com.v2t.puellamagi.client.transformation.model.玩家姿态;
import com.v2t.puellamagi.client.transformation.model.织装过渡;
import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.client.transformation.model.骨骼动作;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.*;

import static com.v2t.puellamagi.client.transformation.model.骨骼动作.*;

/** 导出文件的时间以秒计，所有模型与特效共享同一采样时刻。 */
public final class 演出场景 {
    public record 舞台(float cut, Map<String,Matrix4f> before, Map<String,Matrix4f> after) {}
    public interface 特效 {
        void draw(舞台 stage,Vec3 eye);
    }
    private interface 工厂 {
        特效 create(演出场景 scene,float time,PoseStack stack,MultiBufferSource buffers);
    }
    private final 工厂 renderer;
    public final 演出背景 backdrop;
    private final String sound,fastSound;
    public final 动作 before, after;
    public final Map<String, 曲线> effects;
    public final 曲线 sweep;
    public final 织装过渡 weave;
    public final 演出镜头 shots,wide;
    public record 挂点(String joint,Vector3f point) {
        static 挂点 read(JsonObject obj) {
            return new 挂点(obj.get("joint").getAsString(),方块模型.vec(obj,"point"));
        }
        public Vector3f locate(Map<String,Matrix4f> pose) {
            var matrix=pose.get(joint);
            return matrix==null?null:matrix.transformPosition(new Vector3f(point));
        }
    }
    public final Map<String,挂点> sockets;
    public final float landing, radius, life;

    演出场景(变身演出.外观 entry) throws IOException {
        this(json(entry.resource(entry.scene+".json")),readMotion(entry,"before"),readMotion(entry,"after"));
    }

    public 演出场景(JsonObject scene,动作 before,动作 after) {
        this.before=before;
        this.after=after;
        if (before.duration()!=after.duration() || !Float.isFinite(after.duration()) || !(after.duration()>0))
            throw new IllegalArgumentException("Invalid scene duration");
        renderer=switch(scene.get("renderer").getAsString()) {
            case "dial" -> 时轮特效::new;
            case "threads" -> 蓝丝特效::new;
            default -> throw new IllegalArgumentException("Unknown scene renderer");
        };
        sound=scene.get("sound").getAsString();
        fastSound=scene.get("fastSound").getAsString();
        shots = new 演出镜头(scene.get("shots"));
        wide = new 演出镜头(scene.get("wide"));
        var cut = scene.getAsJsonObject("transition");
        sweep = new 曲线(new float[][]{{num(cut,"begin"),num(cut,"from")},{num(cut,"end"),num(cut,"to")}});
        weave=scene.has("weave")?new 织装过渡(scene.getAsJsonObject("weave")):null;
        var fx = scene.getAsJsonObject("effects");
        var wave = fx.getAsJsonObject("landing");
        landing = num(wave,"time");
        radius = num(wave,"radius");
        life = num(wave,"life");
        var curves = new HashMap<String, 曲线>();
        var anchors = new HashMap<String, 挂点>();
        var gson = new Gson();
        fx.entrySet().forEach(e -> {
            if (!e.getValue().isJsonObject()) return;
            var item=e.getValue().getAsJsonObject();
            if (item.has("joint"))
                anchors.put(e.getKey(),挂点.read(item));
            item.entrySet().forEach(field -> {
                if (!field.getValue().isJsonArray()) return;
                var values=field.getValue().getAsJsonArray();
                if (values.isEmpty() || !values.get(0).isJsonArray()) return;
                String key=e.getKey()+"."+field.getKey();
                var frames=gson.fromJson(values,float[][].class);
                int width=field.getKey().equals("position") ? 4 : 2;
                float last=Float.NEGATIVE_INFINITY;
                for (float[] frame:frames) {
                    if (frame.length!=width || !(frame[0]>last))
                        throw new IllegalArgumentException("Invalid effect curve "+key);
                    for (float value:frame) if (!Float.isFinite(value))
                        throw new IllegalArgumentException("Nonfinite effect key "+key);
                    last=frame[0];
                }
                curves.put(key,new 曲线(frames));
            });
        });
        effects = Map.copyOf(curves);
        sockets = Map.copyOf(anchors);
        backdrop = 演出背景.read(scene.get("backdrop"), effects);
    }

    public float time(float progress) {
        return Math.clamp(progress, 0f, 1f) * after.duration();
    }

    private 演出镜头 camera(变身演出.动画 motion) {
        return motion==变身演出.动画.fast ? wide : shots;
    }

    public 演出镜头.镜位 aim(变身演出.动画 motion,角色骨架 actor,float time) {
        return camera(motion).sample(time,()->actor.matrices(
                new 玩家姿态(actor.gait,time*20,玩家姿态.模式.idle,after,time),false,false));
    }

    public String soundtrack(变身演出.动画 motion) {
        return motion == 变身演出.动画.fast ? fastSound : sound;
    }

    public SimpleSoundInstance audio(变身演出.动画 motion) {
        return new SimpleSoundInstance(变身演出.id(soundtrack(motion)),SoundSource.PLAYERS,.65f,1,
                RandomSource.create(),false,0,net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE,0,0,0,true);
    }

    /** 选模试播与世界演出共用裁面、姿势、挂点和特效。 */
    public void render(AbstractClientPlayer player,角色骨架 actor,PoseStack stack,MultiBufferSource buffers,
                int light,float partial,float time,Vec3 eye,boolean preview) {
        float cut=sweep.at(time,1);
        var emission=effects.get("lighting.power");
        if (emission!=null) {
            int floor=Math.clamp(Math.round(15*emission.at(time,1)),0,15);
            light=LightTexture.pack(Math.max(floor,LightTexture.block(light)),LightTexture.sky(light));
        }
        boolean fitting=weave!=null && time>=weave.wash.start() && time<weave.finish;
        boolean showSource=fitting ? time<weave.overlap.end() : cut<角色骨架.STAGE+8;
        boolean showTarget=fitting || cut>0;
        var source=showSource?外观目录.原版(player.getSkin().model()==PlayerSkin.Model.SLIM):null;
        var a=showSource ? pose(player,source,partial,before,time,preview) : null;
        var b=showTarget ? pose(player,actor,partial,after,time,preview) : null;
        var frame=fitting ? weave.new 帧(time,b) : null;
        if (showSource)
            source.drawFrame(player,stack,buffers,light,a,fitting?Float.NEGATIVE_INFINITY:cut,true,
                    fitting?frame.original:null);
        if (fitting ? time>=weave.overlap.start() : showTarget)
            actor.drawFrame(player,stack,buffers,light,b,fitting?Float.POSITIVE_INFINITY:cut,false,
                    fitting?frame.costume:null);
        renderer.create(this,time,stack,buffers).draw(new 舞台(cut,a,b),eye);
    }

    private Map<String,Matrix4f> pose(AbstractClientPlayer player,角色骨架 model,
                float partial,动作 track,float time,boolean preview) {
        var pose=preview ? new 玩家姿态(model.gait,time*20,玩家姿态.模式.idle,track,time)
                         : new 玩家姿态(player,partial,track,time,model.gait);
        return model.matrices(pose,false,false);
    }

    private static float num(JsonObject obj, String key) { return obj.get(key).getAsFloat(); }

    private static JsonObject json(String file) throws IOException {
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(变身演出.id(file))) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static 动作 readMotion(变身演出.外观 entry,String phase) throws IOException {
        String name=entry.scene+"_"+phase;
        var animation = json(entry.resource(name+".animation.json")).getAsJsonObject("animations").getAsJsonObject(name);
        return 骨骼动作.parse(animation);
    }
}
