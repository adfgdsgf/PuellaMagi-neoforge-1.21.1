package com.v2t.puellamagi.client.transformation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.system.transformation.变身演出;
import com.v2t.puellamagi.常量;
import net.minecraft.client.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 变身渲染 {
    private static CameraType previous;
    private static 变身演出.时间轴 current;
    private static SoundInstance sound;

    public static boolean render(AbstractClientPlayer p,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (!p.hasData(ModCapabilities.变身能力) || p.isInvisible() || p.isSpectator() || !p.isAlive()) return false;
        if (客户端复刻管理器.是否分身回放模式() && p==Minecraft.getInstance().player) return false;
        var cap=p.getData(ModCapabilities.变身能力);
        var fade=cap.是否已变身()?null:解除余光.current(p);
        if (fade==null && !cap.是否已变身()) return false;
        var actor=外观目录.获取(fade==null?cap.获取模型():fade.model());
        if (actor==null) return false;
        long now=p.level().getGameTime();
        var timeline=cap.当前演出(now);
        var scene=外观目录.场景();
        stack.pushPose();
        try {
            float body=Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot);
            stack.mulPose(Axis.YP.rotationDegrees(180-body));
            float unit=角色骨架.UNIT;
            stack.scale(-unit,unit,unit);
            if (timeline==null || scene==null) {
                if (p.isCrouching()) stack.translate(0,2,0);
                if (fade!=null) fade.draw(p,actor,stack,buffers,light,partial);
                else actor.draw(p,stack,buffers,light,partial,null,0,Float.POSITIVE_INFINITY,false);
            } else {
                float time=timeline.进度(now,partial)*scene.after.duration();
                float height=scene.sweep.at(time,1);
                if (height<角色骨架.STAGE+8) {
                    var original=外观目录.原版(p.getSkin().model()==PlayerSkin.Model.SLIM);
                    original.draw(p,stack,buffers,light,partial,scene.before,time,height,true);
                }
                var pose=height>0 ? actor.draw(p,stack,buffers,light,partial,scene.after,time,height,false) : null;
                var camera=Minecraft.getInstance().gameRenderer.getMainCamera();
                var eye=camera.getPosition().subtract(p.getPosition(partial)).yRot(body*Mth.DEG_TO_RAD);
                new 时轮特效(scene,time,stack,buffers).draw(height,pose,eye);
            }
        } finally { stack.popPose(); }
        return true;
    }

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void arm(RenderArmEvent event) {
        var player=event.getPlayer();
        if (player.isInvisible() || player.isSpectator() || !player.hasData(ModCapabilities.变身能力)) return;
        var cap=player.getData(ModCapabilities.变身能力);
        if (!cap.是否已变身()) return;
        var show=cap.当前演出(player.level().getGameTime());
        if (show!=null) {
            var scene=外观目录.场景();
            if (scene!=null && scene.sweep.at(show.进度(player.level().getGameTime(),0)*scene.after.duration(),1)
                    <角色骨架.STAGE*.5f) return;
        }
        var model=外观目录.加载(cap.获取模型());
        if (model==null) return;
        boolean left=event.getArm()==net.minecraft.world.entity.HumanoidArm.LEFT;
        if (model.手臂().drawArm(left,event.getPoseStack(),event.getMultiBufferSource(),event.getPackedLight()))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (p==null || !p.isAlive()) { stop(mc); return; }
        var cap=p.getData(ModCapabilities.变身能力);
        long now=p.level().getGameTime();
        var timeline=cap.当前演出(now);
        if (timeline==null || !外观目录.可用(cap.获取模型())) {
            stop(mc);
            var fade=解除余光.current(p);
            if (fade!=null && mc.getCameraEntity()==p && mc.options.getCameraType().isFirstPerson() && !mc.isPaused())
                fade.firstPerson(p);
            return;
        }
        if (timeline.equals(current)) {
            if (mc.options.getCameraType()!=CameraType.THIRD_PERSON_FRONT) previous=null;
            return;
        }
        stop(mc);
        current=timeline;
        if (mc.getCameraEntity()==p && com.v2t.puellamagi.system.settings.玩家设置管理器.获取布尔(p,
                com.v2t.puellamagi.api.settings.玩家设置项.变身运镜.获取key())) {
            previous=mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (now-timeline.start()<5) {
            String key=timeline.motion()==变身演出.动画.fast ? "transformation.fast" : "transformation.hourglass";
            sound=new SimpleSoundInstance(变身演出.id(key),SoundSource.PLAYERS,.65f,1,
                    RandomSource.create(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true);
            mc.getSoundManager().play(sound);
        }
    }

    public record 取景(net.minecraft.world.phys.Vec3 target,float yaw,float pitch,float roll,float height) {
        public double fov(float distance) {
            return Math.clamp(Math.toDegrees(2*Math.atan2(height,2*distance)),8,85);
        }
    }

    public static 取景 shot(float partial) {
        var mc=Minecraft.getInstance();
        if (previous==null || current==null || mc.player==null || mc.getCameraEntity()!=mc.player
                || mc.options.getCameraType()!=CameraType.THIRD_PERSON_FRONT) return null;
        var scene=外观目录.场景();
        if (scene==null) return null;
        float time=current.进度(mc.player.level().getGameTime(),partial)*scene.after.duration();
        var shots=current.motion()==变身演出.动画.fast ? scene.wide : scene.shots;
        return shots.frame(mc.player,partial,time);
    }

    @SubscribeEvent public static void hideHud(RenderGuiEvent.Pre event) {
        var mc=Minecraft.getInstance();
        if (mc.screen==null && previous!=null && mc.options.getCameraType()==CameraType.THIRD_PERSON_FRONT
                && mc.getCameraEntity()==mc.player) event.setCanceled(true);
    }

    @SubscribeEvent public static void view(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        var frame=shot((float)event.getPartialTick());
        if (frame==null) return;
        float distance=(float)event.getCamera().getPosition().distanceTo(frame.target());
        if (distance>.5f) event.setFOV(frame.fov(distance));
    }

    private static void stop(Minecraft mc) {
        if (previous!=null && mc.options.getCameraType()==CameraType.THIRD_PERSON_FRONT)
            mc.options.setCameraType(previous);
        if (sound!=null) mc.getSoundManager().stop(sound);
        previous=null; current=null; sound=null;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        stop(Minecraft.getInstance());
        解除余光.clear();
        外观目录.刷新();
    }

    @EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class 资源事件 {
        @SubscribeEvent public static void register(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager->外观目录.刷新());
        }
    }
}
