package com.v2t.puellamagi.client.input;

import com.v2t.puellamagi.foundation.input.划动;
import com.v2t.puellamagi.api.input.划动技能;
import com.v2t.puellamagi.foundation.input.划动识别;
import com.v2t.puellamagi.client.input.gesture.划动拖影;
import com.v2t.puellamagi.foundation.input.指向移动;
import com.v2t.puellamagi.foundation.input.拖动轴;
import com.v2t.puellamagi.client.keybind.按键绑定;
import com.v2t.puellamagi.client.timestop.时停冻结帧;
import com.v2t.puellamagi.client.客户端技能开启缓存;
import com.v2t.puellamagi.core.config.客户端配置;
import com.v2t.puellamagi.core.network.packets.c2s.划动请求包;
import com.v2t.puellamagi.core.network.packets.c2s.技能交互请求包;
import com.v2t.puellamagi.system.development.可开发技能;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.system.skill.技能注册表;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;

/** 一个输入只归一个正在操作的技能。按住划动优先，连续手势沿用起手目标，转向始终交给原版。 */
public final class 指向输入 {
    private 指向输入() {}
    private record 笔(int 槽, ResourceLocation 技能, 划动识别 识别) {
        void 发送(划动 stroke) { 网络工具.发送到服务端(new 划动请求包(技能, stroke)); }
    }
    private record 轴(ResourceLocation 技能, int 目标, 拖动轴 识别) {}
    private static 笔 划线;
    private static 轴 拖动;

    public static void 按下(int slot, 划动技能 skill) {
        if (!可输入() || 划线 != null) return;
        拖动 = null;
        划动拖影.清除全部();
        划线 = new 笔(slot, skill.获取ID(), new 划动识别(skill.最小划幅(), 客户端配置.划动静止速度.get(), 客户端配置.划动停顿.get()));
    }

    public static void 松开(int slot) {
        if (划线 == null || 划线.槽 != slot) return;
        if (可输入()) 划线.识别.结束().ifPresent(划线::发送);
        划线 = null;
    }

    public static void 清除全部() {
        方案选择.取消();
        划线 = null;
        拖动 = null;
        划动拖影.清除全部();
    }

    private static boolean 可输入() {
        var mc = Minecraft.getInstance();
        return mc.isWindowActive() && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.screen == null && mc.getOverlay() == null && !mc.isPaused() && !时停冻结帧.处于冻结状态()
                && !客户端复刻管理器.本地玩家是否输入回放中() && !客户端复刻管理器.是否正在重放事件();
    }

    public static boolean 接管选择(LocalPlayer p, double degrees) {
        return !划动中() && 可输入() && 方案选择.移动(p,degrees);
    }

    public static void 记录拖动(LocalPlayer p, 指向移动 sample) {
        if (拖动 == null || !按键绑定.技能修饰键.isDown() || !可输入()) return;
        拖动.识别.采样(sample, p.getYRot(), p.getXRot());
    }

    public static boolean 选中(ResourceLocation skill, int id) {
        return 拖动 != null && 拖动.技能.equals(skill) && 拖动.目标 == id;
    }

    public static boolean 划动中() { return 划线 != null; }
    public static boolean 拖动中() { return 拖动 != null; }

    public static void 记录划动(LocalPlayer p, 指向移动 delta) {
        if (划线 == null || !可输入() || !delta.有效()) return;
        划线.识别.采样(p.getYRot(), p.getXRot(), delta).ifPresent(划线::发送);
        划动拖影.记录(p, delta);
    }

    /** 将任意帧率的输入合并到每刻至多一个速度请求。停止时没有持续命令需要撤销。 */
    static void tick() {
        if (划线 != null) {
            if (!可输入()) 清除全部();
            return;
        }
        if (!按键绑定.技能修饰键.isDown() || !可输入() || !客户端配置.启用拖动.get()) {
            拖动 = null;
            return;
        }
        var p = Minecraft.getInstance().player;
        // 先消费上次瞄准后的移动。甩动途中即使准星扫过另一条线也不重新选取。
        if (拖动 != null) {
            var speed = 拖动.识别.取甩速(1.0 / SharedConstants.TICKS_PER_SECOND);
            if (speed.lengthSqr() > 0 && 客户端技能开启缓存.获取开启集合(p.getUUID()).contains(拖动.技能)) {
                网络工具.发送到服务端(技能交互请求包.拖动(拖动.技能, 拖动.目标, speed));
                return;
            }
        }
        for (var id : 客户端技能开启缓存.获取开启集合(p.getUUID())) {
            if (!(技能注册表.获取实例(id).orElse(null) instanceof 可开发技能 skill)) continue;
            var target = skill.拖动目标(p);
            if (target.isEmpty()) continue;
            if (!选中(id, target.getAsInt())) 拖动 = new 轴(id, target.getAsInt(),
                    new 拖动轴(客户端配置.拖动起步角.get(), 客户端配置.拖动满速.get()));
            return;
        }
        拖动 = null;
    }
}
