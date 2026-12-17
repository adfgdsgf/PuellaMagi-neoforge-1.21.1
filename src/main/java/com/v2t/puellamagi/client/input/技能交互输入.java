package com.v2t.puellamagi.client.input;

import com.v2t.puellamagi.foundation.input.技能交互;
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

/** 仅在游戏内接管技能声明的修饰点击和滚轮。连续输入交给指向输入。 */
@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public final class 技能交互输入 {
    private 技能交互输入() {}

    static Optional<技能交互> 解析(int button, int action, boolean modified) {
        if (!modified || action != GLFW.GLFW_PRESS) return Optional.empty();
        return switch (button) {
            case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> Optional.of(技能交互.使用);
            case GLFW.GLFW_MOUSE_BUTTON_LEFT -> Optional.of(技能交互.取消);
            case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> Optional.of(技能交互.中键);
            default -> Optional.empty();
        };
    }

    @SubscribeEvent
    public static void 更新(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        指向输入.tick();
    }

    @SubscribeEvent
    public static void 滚轮(InputEvent.MouseScrollingEvent event) {
        double y = event.getScrollDeltaY();
        if (y == 0 || 客户端复刻管理器.本地玩家是否输入回放中()) return;
        if (发送(y > 0 ? 技能交互.上滚 : 技能交互.下滚)) event.setCanceled(true);
    }

    static boolean 尝试处理(int button, int action) {
        boolean modified = 按键绑定.技能修饰键.isDown() || 槽位组合输入.按住中();
        return 解析(button, action, modified).filter(技能交互输入::发送).isPresent();
    }

    private static boolean 发送(技能交互 input) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (mc.screen != null || mc.getOverlay() != null || p == null || !p.isAlive() || p.isSpectator()
                || 时停冻结帧.处于冻结状态()) return false;
        if (!按键绑定.技能修饰键.isDown()) return 槽位组合输入.组合(p,input);
        for (var id : 客户端技能开启缓存.获取开启集合(p.getUUID())) {
            if (技能注册表.获取实例(id).orElse(null) instanceof 可开发技能 skill
                    && skill.接收交互(p,input)) {
                网络工具.发送到服务端(new 技能交互请求包(id, input));
                return true;
            }
        }
        return false;
    }
}
