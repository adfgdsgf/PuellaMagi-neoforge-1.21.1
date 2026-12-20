package com.v2t.puellamagi.client.input;

import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.client.heartseed.flow.临场塑造;
import com.v2t.puellamagi.client.keybind.按键绑定;
import com.v2t.puellamagi.client.timestop.时停冻结帧;
import com.v2t.puellamagi.client.客户端技能开启缓存;
import com.v2t.puellamagi.core.network.packets.c2s.技能交互请求包;
import com.v2t.puellamagi.system.development.可开发技能;
import com.v2t.puellamagi.system.skill.技能注册表;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import org.lwjgl.glfw.GLFW;

import java.util.Optional;

/** 只接管开启技能明确声明的按键。修饰键和槽位组合优先，松开还给原来接手的技能。连续输入交给指向输入。 */
@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public final class 技能交互输入 {
    private 技能交互输入() {}
    private static net.minecraft.resources.ResourceLocation 左键归属;

    static Optional<技能交互> 解析(int button, int action, boolean modified) {
        if (!modified || action != GLFW.GLFW_PRESS) return Optional.empty();
        return switch (button) {
            case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> Optional.of(技能交互.使用);
            case GLFW.GLFW_MOUSE_BUTTON_LEFT -> Optional.of(技能交互.取消);
            case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> Optional.of(技能交互.中键);
            default -> Optional.empty();
        };
    }

    private static void 修饰键变化(boolean 按下) {
        临场塑造.切换转向(按下);
        指向输入.修饰键变化(按下);
    }

    /** 两次按放可能落在同一游戏刻里，按实际绑定记录每次起手。 */
    @SubscribeEvent
    public static void 键盘修饰键(InputEvent.Key event) {
        if(event.getAction()!=GLFW.GLFW_REPEAT && 按键绑定.技能修饰键.matches(event.getKey(),event.getScanCode()))
            修饰键变化(event.getAction()==GLFW.GLFW_PRESS);
    }

    @SubscribeEvent
    public static void 鼠标修饰键(InputEvent.MouseButton.Post event) {
        if(按键绑定.技能修饰键.matchesMouse(event.getButton()))
            修饰键变化(event.getAction()==GLFW.GLFW_PRESS);
    }

    @SubscribeEvent
    public static void 更新(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        指向输入.tick();
        var mc=Minecraft.getInstance();
        if (左键归属!=null && (mc.player==null || !客户端技能开启缓存.获取开启集合(mc.player.getUUID()).contains(左键归属))) 左键归属=null;
        if (左键归属!=null && (!mc.isWindowActive() || mc.screen!=null || mc.getOverlay()!=null)) 松开左键();
    }

    @SubscribeEvent
    public static void 滚轮(InputEvent.MouseScrollingEvent event) {
        double y = event.getScrollDeltaY();
        if (y == 0 || 客户端复刻管理器.本地玩家是否输入回放中()) return;
        if (临场塑造.调倾角(y) || 发送(y > 0 ? 技能交互.上滚 : 技能交互.下滚)
                || 直接(y > 0 ? 技能交互.滚轮向前 : 技能交互.滚轮向后)) event.setCanceled(true);
    }

    static boolean 尝试处理(int button, int action) {
        if(button==GLFW.GLFW_MOUSE_BUTTON_LEFT && action==GLFW.GLFW_RELEASE && 左键归属!=null) {
            松开左键();
            return true;
        }
        if(button==GLFW.GLFW_MOUSE_BUTTON_RIGHT && action==GLFW.GLFW_PRESS && 临场塑造.放弃()) return true;
        boolean modified = 按键绑定.技能修饰键.isDown() || 槽位组合输入.按住中();
        if(解析(button,action,modified).filter(技能交互输入::发送).isPresent()) return true;
        if(action!=GLFW.GLFW_PRESS) return false;
        return switch(button) {
            case GLFW.GLFW_MOUSE_BUTTON_LEFT -> 直接(技能交互.左键按下);
            case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> 直接(技能交互.右键按下);
            case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> !modified && 直接(技能交互.中键按下);
            default -> false;
        };
    }

    private static void 松开左键() {
        var id=左键归属;
        左键归属=null;
        if(Minecraft.getInstance().getConnection()!=null)
            网络工具.发送到服务端(new 技能交互请求包(id,技能交互.左键松开));
    }

    private static boolean 可交互(Minecraft mc) {
        var p=mc.player;
        return mc.screen==null && mc.getOverlay()==null && p!=null && p.isAlive() && !p.isSpectator()
                && !时停冻结帧.处于冻结状态();
    }

    private static boolean 发送(技能交互 input) {
        var mc=Minecraft.getInstance();
        if(!可交互(mc)) return false;
        return 按键绑定.技能修饰键.isDown()?直接(input):槽位组合输入.组合(mc.player,input);
    }

    private static boolean 直接(技能交互 input) {
        var mc=Minecraft.getInstance();
        if(!可交互(mc)) return false;
        var p=mc.player;
        可开发技能 接收者=null;
        for (var id : 客户端技能开启缓存.获取开启集合(p.getUUID())) {
            if (!(技能注册表.获取实例(id).orElse(null) instanceof 可开发技能 skill)
                    || !skill.接收交互(p,input)) continue;
            接收者=skill;
            if (!skill.备用交互(input)) break;
        }
        if (接收者==null) return false;
        var 编号=接收者.获取ID();
        if (input==技能交互.左键按下 && 接收者.接收交互(p,技能交互.左键松开)) 左键归属=编号;
        网络工具.发送到服务端(new 技能交互请求包(编号,input));
        return true;
    }
}
