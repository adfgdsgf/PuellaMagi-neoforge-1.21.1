package com.v2t.puellamagi.client.animation;

import com.v2t.puellamagi.foundation.animation.操作手位;

import com.v2t.puellamagi.system.heartseed.workspace.试样操纵;
import com.v2t.puellamagi.client.input.指向输入;
import com.v2t.puellamagi.core.config.客户端配置;
import com.v2t.puellamagi.foundation.animation.手势动作;
import com.v2t.puellamagi.foundation.input.指向移动;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.HumanoidArm;

/** 本地操作的帧时钟。镜头、手臂与光标读取同一帧，独立于具体技能。 */
public final class 手势动画 {
    private 手势动画() {}
    private static final 手势动作 动作 = new 手势动作();
    private static 手势动作.帧 当前 = 手势动作.帧.静止;
    private static HumanoidArm 手;
    private static long 上帧;

    public static 手势动作.帧 当前帧() { return 当前; }
    public static HumanoidArm 操作侧() { return 手; }
    public static void 采样(指向移动 sample) { 动作.采样(sample); }
    public static void 收笔() { 动作.收笔(); }

    public static void 清除() {
        动作.清除();
        当前 = 手势动作.帧.静止;
        手 = null;
        上帧 = 0;
    }

    static boolean 施法中(net.minecraft.world.entity.player.Player p) {
        return 试样操纵.引导中(p) || com.v2t.puellamagi.system.heartseed.flow.雾团快照.牵引中(p);
    }

    public static void 更新() {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.getCameraEntity() != p || !p.isAlive() || p.isSpectator()
                || mc.screen != null || !mc.isWindowActive() || mc.isPaused() || p.isScoping()) {
            清除();
            return;
        }
        boolean active = 指向输入.手势中() || 施法中(p);
        boolean pen = 指向输入.划动中();
        if (active) 手 = pen ? p.getMainArm() : 操作手位.优先空手(p);
        boolean focus = active && pen && !mc.options.getCameraType().isMirrored()
                && 客户端配置.划动镜头.get() == 客户端配置.手势视角.PRECISION;
        long now = Util.getNanos();
        当前 = 动作.推进(上帧 == 0 ? 0 : (now - 上帧) * 1e-9, active, focus, 指向输入.笔迹());
        上帧 = now;
        if (当前 == 手势动作.帧.静止) 手 = null;
    }
}
