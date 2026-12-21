package com.v2t.puellamagi.client.transformation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.v2t.puellamagi.api.settings.玩家设置项;
import com.v2t.puellamagi.client.transformation.model.悬物动作;
import com.v2t.puellamagi.client.transformation.model.悬物渲染;
import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.client.heartseed.强化辉纹;
import com.v2t.puellamagi.client.transformation.model.玩家姿态;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.system.settings.玩家设置管理器;
import com.v2t.puellamagi.system.transformation.变身演出;
import com.v2t.puellamagi.常量;
import net.minecraft.client.*;
import net.minecraft.client.player.AbstractClientPlayer;
import com.v2t.puellamagi.client.clone.分身实体;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.util.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 变身渲染 {
    private static CameraType previous;
    private static 变身演出.时间轴 current;
    private static SoundInstance sound;

    private static AbstractClientPlayer 外观来源(AbstractClientPlayer player) {
        return player instanceof 分身实体 mirror ? mirror.外观来源() : player;
    }

    /** 只影响客户端脚边扬尘，移动速度和地面判定仍由原版处理。 */
    public static boolean 悬浮疾跑(AbstractClientPlayer player) {
        var owner = 外观来源(player);
        if (!owner.hasData(模组附件.变身能力)) return false;
        var cap = owner.getData(模组附件.变身能力);
        if (!cap.是否已变身() || cap.当前演出(player.level().getGameTime()) != null) return false;
        var actor = 外观目录.获取(cap.获取模型());
        return actor != null && actor.gait != null && actor.gait.runInFlight();
    }

    public static boolean render(AbstractClientPlayer p,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        var owner = 外观来源(p);
        if (!owner.hasData(模组附件.变身能力) || p.isInvisible() || p.isSpectator() || p.isRemoved() || p.isDeadOrDying()) return false;
        if (客户端复刻管理器.是否分身回放模式() && p==Minecraft.getInstance().player) return false;
        var cap=owner.getData(模组附件.变身能力);
        var fade=cap.是否已变身()?null:解除余光.current(owner);
        if (fade==null && !cap.是否已变身()) return false;
        var actor=外观目录.获取(fade==null?cap.获取模型():fade.model());
        if (actor==null) return false;
        long now=p.level().getGameTime();
        var timeline=cap.当前演出(now);
        var scene=外观目录.场景(cap.获取模型());
        // 本人全屏背景在 HUD 阶段只提交一次。旁观客户端始终使用世界坐标。
        if (timeline!=null && scene!=null && p==Minecraft.getInstance().player && backdrop()) return true;
        stack.pushPose();
        try {
            float body=Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot);
            stack.mulPose(Axis.YP.rotationDegrees(180-body));
            float unit=角色骨架.UNIT;
            stack.scale(-unit,unit,unit);
            if (timeline==null || scene==null) {
                if (p.isCrouching()) stack.translate(0,2,0);
                if (fade!=null) fade.draw(p,actor,stack,buffers,light,partial);
                else {
                    var 姿态=actor.drawPose(p,stack,buffers,light,new 玩家姿态(p,partial,null,0,actor.gait),
                            Float.POSITIVE_INFINITY,false,true,强化辉纹.取(p,partial));
                    com.v2t.puellamagi.client.heartseed.手部挂点.取姿(p,actor,姿态,body);
                    com.v2t.puellamagi.client.heartseed.强化反馈.取姿(p,actor,姿态,body);
                }
            } else {
                float time=scene.time(timeline.进度(now,partial));
                var camera=Minecraft.getInstance().gameRenderer.getMainCamera();
                var eye=camera.getPosition().subtract(p.getPosition(partial)).yRot(body*Mth.DEG_TO_RAD);
                scene.render(p,actor,stack,buffers,light,partial,time,eye,false);
            }
        } finally { stack.popPose(); }
        return true;
    }

    @SubscribeEvent
    public static void pose(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) return;
        var owner = 外观来源(player);
        if (owner.hasData(模组附件.变身能力)) {
            var cap = owner.getData(模组附件.变身能力);
            var actor = cap.是否已变身() ? 外观目录.获取(cap.获取模型()) : null;
            if (actor != null && actor.gait != null && actor.gait.suspension() != null) {
                悬物动作.tick(player);
                return;
            }
        }
        悬物动作.forget(player);
    }

    private static 外观目录.外观 firstPerson(AbstractClientPlayer player) {
        if (player.isInvisible() || player.isSpectator() || !player.hasData(模组附件.变身能力)) return null;
        var cap=player.getData(模组附件.变身能力);
        if (!cap.是否已变身()) return null;
        var show=cap.当前演出(player.level().getGameTime());
        if (show!=null) {
            var scene=外观目录.场景(cap.获取模型());
            if (scene!=null && scene.sweep.at(scene.time(show.进度(player.level().getGameTime(),0)),1)
                    <角色骨架.STAGE*.5f) return null;
        }
        var model=外观目录.加载(cap.获取模型());
        if (model==null || model.arms()==null) return null;
        return model;
    }

    @SubscribeEvent
    public static void distantItem(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || event.getCamera().isDetached() || event.getCamera().getEntity() != player
                || mc.options.hideGui || player.isScoping()) return;
        var model = firstPerson(player);
        if (model != null && model.main().gait != null && model.main().gait.suspension() != null)
            悬物渲染.distant(player, model.main().gait.suspension(), event);
    }

    @SubscribeEvent
    public static void item(RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        if (player == null || event.getItemStack().isEmpty()) return;
        var model = firstPerson(player);
        if (model == null || model.main().gait == null) return;
        var projection = model.main().gait.suspension();
        if (projection != null && 悬物渲染.first(player, model.arms(), projection, event))
            event.setCanceled(true);
    }

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void arm(RenderArmEvent event) {
        var model = firstPerson(event.getPlayer());
        if (model == null) return;
        boolean left=event.getArm()==net.minecraft.world.entity.HumanoidArm.LEFT;
        if (model.arms().drawArm(left,event.getPoseStack(),event.getMultiBufferSource(),event.getPackedLight(),强化辉纹.取(event.getPlayer(),Minecraft.getInstance().gameRenderer.getMainCamera().getPartialTickTime()))) {
            com.v2t.puellamagi.client.heartseed.前臂缠丝.变身(event.getPlayer(), left, event.getPoseStack(), event.getMultiBufferSource());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (p==null || !p.isAlive()) { stop(mc); return; }
        var cap=p.getData(模组附件.变身能力);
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
        if (mc.getCameraEntity()==p && 玩家设置管理器.获取布尔(p,玩家设置项.变身运镜.获取key())) {
            previous=mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (now-timeline.start()<5) {
            var scene=外观目录.场景(cap.获取模型());
            sound=scene.audio(timeline.motion());
            mc.getSoundManager().play(sound);
        }
    }

    public record 取景(net.minecraft.world.phys.Vec3 target,float yaw,float pitch,float roll,float height) {
        public float distance() {
            return Math.clamp((float)(height/(2*Math.tan(Math.toRadians(7)))),1.05f,4f);
        }
        public double fov(float distance) {
            return Math.clamp(Math.toDegrees(2*Math.atan2(height,2*distance)),8,85);
        }
    }

    private static boolean directing() {
        var mc=Minecraft.getInstance();
        return previous!=null && current!=null && mc.player!=null && mc.getCameraEntity()==mc.player
                && mc.options.getCameraType()==CameraType.THIRD_PERSON_FRONT;
    }

    private static boolean backdrop() {
        var mc=Minecraft.getInstance();
        return directing() && mc.screen==null && !mc.options.hideGui && mc.getOverlay()==null
                && 玩家设置管理器.获取布尔(mc.player,玩家设置项.变身背景.获取key());
    }

    public static 取景 shot(float partial) {
        var mc=Minecraft.getInstance();
        if (!directing() || backdrop()) return null;
        var id=mc.player.getData(模组附件.变身能力).获取模型();
        var scene=外观目录.场景(id);
        var actor=外观目录.获取(id);
        if (scene==null || actor==null) return null;
        float time=scene.time(current.进度(mc.player.level().getGameTime(),partial));
        return scene.aim(current.motion(),actor,time).frame(mc.player,partial);
    }

    @SubscribeEvent public static void hideHud(RenderGuiEvent.Pre event) {
        var mc=Minecraft.getInstance();
        var player=mc.player;
        if (!directing() || mc.screen!=null) return;
        event.setCanceled(true);
        if (!backdrop()) return;
        var id=player.getData(模组附件.变身能力).获取模型();
        var scene=外观目录.场景(id);
        var actor=外观目录.获取(id);
        if (actor==null || scene==null) return;
        var g=event.getGuiGraphics();
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float t=scene.time(current.进度(player.level().getGameTime(),partial));
        演出画布.draw(g,player,actor,scene,current.motion(),t,partial,0,0,g.guiWidth(),g.guiHeight(),false);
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
