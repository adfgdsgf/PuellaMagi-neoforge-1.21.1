package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵.动作;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/** 真实世界内的一组临时魔力。使用当前观察者的相机和深度缓冲，无独立 Screen。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 魔力开发空间 {
    private static final 空间操纵 手=new 空间操纵();
    private static final 空间画笔 笔=new 空间画笔();
    private static final Map<Player,空间样品> 动画=new HashMap<>();
    private static boolean 离开中;

    private 魔力开发空间() {}

    public static void 开启() {
        手.清空();
        离开中=false;
        Minecraft.getInstance().setScreen(null);
        手.发送(动作.引出);
    }

    public static boolean 操纵中() {
        var mc=Minecraft.getInstance();
        return !离开中 && mc.player!=null && mc.screen==null && mc.getOverlay()==null
                && mc.getCameraEntity()==mc.player && 试样操纵.读取(mc.player)!=null
                && !客户端复刻管理器.本地玩家是否输入回放中();
    }

    private static void 退出() {
        手.清空();
        离开中=true;
        手.发送(动作.收回);
    }

    public static boolean 键盘(int 键,int 状态) {
        if (键!=GLFW.GLFW_KEY_ESCAPE || 状态!=GLFW.GLFW_PRESS || !操纵中()) return false;
        退出();
        return true;
    }

    public static boolean 鼠标(int 键,int 状态) {
        return 操纵中() && 手.按键(键,状态);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void 滚轮(InputEvent.MouseScrollingEvent event) {
        if (!操纵中() || event.getScrollDeltaY()==0) return;
        if (手.指向!=null || 手.握住!=null)
            手.发送(event.getScrollDeltaY()>0?动作.上滚:动作.下滚);
        event.setCanceled(true);
    }

    @SubscribeEvent public static void 检查(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || 试样操纵.读取(mc.player)==null) {
            手.清空();
            离开中=false;
        } else if (!离开中) {
            if (mc.screen!=null || !mc.player.isAlive() || mc.getCameraEntity()!=mc.player) 退出();
            else if (!mc.isWindowActive()) 手.松开();
        }
        if (!动画.isEmpty()) 动画.keySet().removeIf(p->p.isRemoved() || 试样操纵.读取(p)==null);
    }

    @SubscribeEvent public static void 卸载(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            动画.clear();
            笔.清空();
            手.清空();
            离开中=false;
        }
    }

    public static void 绘制(RenderLevelStageEvent event) {
        var mc=Minecraft.getInstance();
        if(mc.level==null) return;
        var 相机=event.getCamera();
        float 帧=相机.getPartialTickTime();
        空间取景 视=null;
        for(var 人:mc.level.players()) {
            var 样=试样操纵.读取(人);
            if (样==null || (人!=mc.player && 人.isInvisibleTo(mc.player)) || 人.isSpectator()
                    || 样.中心().distanceToSqr(相机.getPosition())>64*64) continue;
            if (视==null) 视=new 空间取景(相机.getPosition(),new Vec3(相机.getLeftVector()).reverse(),
                    new Vec3(相机.getUpVector()).reverse(),new Vec3(相机.getLookVector()));
            var 现=动画.get(人);
            if (现==null || 现.起始!=样.起始()) {
                现=new 空间样品(样);
                动画.put(人,现);
            }
            boolean 本人=人==mc.player;
            笔.清空();
            现.画(笔,视,样,人,帧,mc.level.getGameTime()+帧,本人?手.指向:null,本人 && !相机.isDetached());
            笔.绘制(event,视);
            if (本人) {
                var 终=视.眼().add(视.前().scale(12));
                var 界=mc.level.clip(new ClipContext(视.眼(),终,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,人));
                double 限=界.getType()==HitResult.Type.MISS?12:视.眼().distanceTo(界.getLocation());
                手.指向=笔.选取(0,0,限);
            }
        }
    }
}
