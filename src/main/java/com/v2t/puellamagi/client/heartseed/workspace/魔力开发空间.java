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
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/** 真实世界内的一组临时魔力。使用当前观察者的相机和深度缓冲，无独立 Screen。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 魔力开发空间 {
    private static final 空间操纵 手=new 空间操纵();
    private static final 工坊操纵 工坊=new 工坊操纵(手);
    private static final Map<Player,魔力光幕> 在场=new HashMap<>();
    private static long 收束至;
    private static final 空间画笔 笔=new 空间画笔();
    private static final Map<Player,空间样品> 动画=new HashMap<>();
    private static boolean 离开中;

    private 魔力开发空间() {}

    public static void 开启() {
        var mc=Minecraft.getInstance();
        if (mc.player==null) return;
        离开中=false;
        mc.setScreen(null);
        if (试样操纵.读取(mc.player)==null) {
            手.清空();
            手.发送(动作.引出);
        }
    }

    public static boolean 操纵中() {
        var mc=Minecraft.getInstance();
        return !离开中 && mc.player!=null && mc.isWindowActive() && mc.screen==null && mc.getOverlay()==null
                && mc.getCameraEntity()==mc.player && 试样操纵.读取(mc.player)!=null
                && !客户端复刻管理器.本地玩家是否输入回放中();
    }

    public static boolean 光幕中() {
        return 操纵中() && 试样操纵.读取(Minecraft.getInstance().player).构图().光幕().isPresent();
    }

    public static com.v2t.puellamagi.foundation.client.surface.幕间指针 指针() {return 工坊.指针;}
    public static float 掌中(Player 玩家) {
        var 屏=在场.get(玩家);
        return 屏==null?0:(float)屏.掌中();
    }
    public static boolean 显示笔尖() {return 光幕中() && 工坊.显示笔尖();}
    public static boolean 移动光标(net.minecraft.client.MouseHandler 鼠标) {
        boolean 绘制=光幕中() && 工坊.使用指针();
        工坊.指针.桌面模式(绘制);
        if(绘制) 工坊.指针.移动(鼠标);
        else if(!工坊.使用指针()) 工坊.转向(鼠标.getXVelocity(),鼠标.getYVelocity());
        return 绘制;
    }

    private static void 退出() {
        if(光幕中()) {
            工坊.取消();
            收束至=net.minecraft.Util.getMillis()+240;
            离开中=true;
            return;
        }
        手.挂起();
        手.清空();
        离开中=true;
        手.发送(动作.收回);
    }

    public static boolean 键盘(int 键,int 状态) {
        if(状态==GLFW.GLFW_RELEASE && (键==GLFW.GLFW_KEY_LEFT_SHIFT || 键==GLFW.GLFW_KEY_RIGHT_SHIFT) && 光幕中())
            工坊.完成缩放();
        if (键!=GLFW.GLFW_KEY_ESCAPE || 状态!=GLFW.GLFW_PRESS || !操纵中()) return false;
        if(光幕中() && (工坊.使用!=null || 工坊.翻开())) { 工坊.取消();工坊.翻至(工坊操纵.书页.创作); }
        else 退出();
        return true;
    }

    public static boolean 鼠标(int 键,int 状态) {
        return 操纵中() && (光幕中()?工坊.按键(键,状态,net.minecraft.client.gui.screens.Screen.hasShiftDown()):手.按键(键,状态));
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void 滚轮(InputEvent.MouseScrollingEvent event) {
        if (!操纵中() || event.getScrollDeltaY()==0) return;
        int 步=event.getScrollDeltaY()>0?1:-1;
        if(光幕中()) 工坊.滚动(event.getScrollDeltaY(),net.minecraft.client.gui.screens.Screen.hasShiftDown());
        else 手.滚动(步);
        event.setCanceled(true);
    }

    // 单机暂停会停止客户端刻，在界面打开时立即释放，不等下一刻。
    @SubscribeEvent public static void 暂停(ScreenEvent.Opening event) {
        if (event.getNewScreen()!=null) { 手.挂起();工坊.取消(); }
    }

    @SubscribeEvent public static void 检查(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || 试样操纵.读取(mc.player)==null) {
            手.清空();
            工坊.清空();
            离开中=false;
            收束至=0;
        } else if(离开中 && 收束至!=0 && net.minecraft.Util.getMillis()>=收束至) {
            手.发送(动作.收回);
            收束至=0;
        } else if (!离开中 && !操纵中()) {手.挂起();工坊.取消();}
        else if(!离开中 && 光幕中()) 工坊.检查回形(试样操纵.读取(mc.player));
        if(!在场.isEmpty()) 在场.keySet().removeIf(p->p.isRemoved() || 试样操纵.读取(p)==null
                || 试样操纵.读取(p).构图().光幕().isEmpty());
        if (!动画.isEmpty()) 动画.keySet().removeIf(p->p.isRemoved() || 试样操纵.读取(p)==null);
    }

    @SubscribeEvent public static void 卸载(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            动画.clear();
            在场.clear();
            工坊.清空();
            收束至=0;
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
            if(样.构图().光幕().isPresent()) {
                var 屏=在场.get(人);
                if(屏==null || 屏.起始!=样.起始()) {
                    屏=new 魔力光幕(样);
                    在场.put(人,屏);
                }
                屏.绘制(event,视,样,人,人==mc.player && 操纵中()?工坊:null,人==mc.player && 离开中);
                continue;
            }
            var 现=动画.get(人);
            if (现==null || 现.起始!=样.起始()) {
                现=new 空间样品(样);
                动画.put(人,现);
            }
            boolean 本人=人==mc.player;
            笔.清空();
            现.画(笔,视,样,人,帧,mc.level.getGameTime()+帧,本人?手:null,本人 && !相机.isDetached());
            笔.绘制(event,视);
            if (本人 && 操纵中()) {
                var 终=视.眼().add(视.前().scale(12));
                var 界=mc.level.clip(new ClipContext(视.眼(),终,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,人));
                double 限=界.getType()==HitResult.Type.MISS?12:视.眼().distanceTo(界.getLocation());
                var 部件=笔.选取(0,0,限);
                手.面板.画(event,笔,视,人,样,手,限);
                手.指向(样,视,限,部件);
            }
        }
    }
}
