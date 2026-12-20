package com.v2t.puellamagi.client.input;

import com.v2t.puellamagi.foundation.input.按住目标;
import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.input.划动;
import com.v2t.puellamagi.api.input.划动技能;
import com.v2t.puellamagi.foundation.input.划动识别;
import com.v2t.puellamagi.client.animation.手势动画;
import com.v2t.puellamagi.client.animation.手势镜头;
import com.v2t.puellamagi.foundation.input.指向移动;
import com.v2t.puellamagi.foundation.input.拖动轴;
import com.v2t.puellamagi.client.keybind.按键绑定;
import com.v2t.puellamagi.client.timestop.时停冻结帧;
import com.v2t.puellamagi.client.客户端技能开启缓存;
import com.v2t.puellamagi.core.config.客户端配置;
import com.v2t.puellamagi.core.network.packets.c2s.划动请求包;
import com.v2t.puellamagi.core.network.packets.c2s.技能交互请求包;
import com.v2t.puellamagi.system.development.拖动技能;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.system.skill.技能注册表;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** 一个输入只归一个正在操作的技能。按住划动优先，连续手势沿用起手目标，仅在技能实际接管时抑制转向。 */
public final class 指向输入 {
    private 指向输入() {}
    private record 笔(int 槽, ResourceLocation 技能, 划动识别 识别) {
        void 发送(划动 stroke) { 网络工具.发送到服务端(new 划动请求包(技能, stroke)); }
    }
    private record 轴(拖动技能 定义, int 目标, 拖动轴 识别) {
        ResourceLocation 技能() { return 定义.获取ID(); }
    }
    private static final double 采样周期 = 1.0 / SharedConstants.TICKS_PER_SECOND;
    private static 笔 划线;
    private static final 按住目标<轴> 抓取 = new 按住目标<>();
    private static 轴 已甩动;
    private static 轴 持续;

    /** 一次连续拖动只发送一次结束事件。没有移动的帧仍属于按住期间。 */
    private static void 松手() {
        var active = 持续;
        持续 = null;
        if (active != null && Minecraft.getInstance().getConnection() != null)
            网络工具.发送到服务端(new 技能交互请求包(active.技能(), 技能交互.松手));
    }

    private static double 手动横移, 手动纵移;

    public static void 放弃跟拍() { 已甩动 = null; }

    private static double 手动瞄准(指向移动 sample) {
        if (已甩动 != null) {
            手动横移 += sample.横移();
            手动纵移 += sample.纵移();
            if (Math.hypot(手动横移, 手动纵移) > 客户端配置.拖动起步角.get()) 放弃跟拍();
        }
        return 1;
    }

    public static Entity 跟拍目标(LocalPlayer p) {
        if (已甩动 == null) return null;
        if (!允许拖动()) {
            放弃跟拍();
            return null;
        }
        var id = 已甩动.定义.跟拍实体(p, 已甩动.目标);
        return id.isEmpty() ? null : p.level().getEntity(id.getAsInt());
    }

    public static void 按下(int slot, 划动技能 skill) {
        if (!可输入() || 划线 != null) return;
        松手();
        抓取.松开();
        放弃跟拍();
        手势动画.收笔();
        划线 = new 笔(slot, skill.获取ID(), new 划动识别(skill.最小划幅(), 客户端配置.划动静止速度.get(), 客户端配置.划动停顿.get()));
    }

    public static void 松开(int slot) {
        if (划线 == null || 划线.槽 != slot) return;
        if (可输入()) 划线.识别.结束().ifPresent(划线::发送);
        划线 = null;
        手势动画.收笔();
    }

    public static void 清除全部() {
        方案选择.取消();
        槽位组合输入.取消();
        划线 = null;
        松手();
        抓取.松开();
        放弃跟拍();
        手势动画.清除();
    }

    private static boolean 可输入() {
        var mc = Minecraft.getInstance();
        return mc.isWindowActive() && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.screen == null && mc.getOverlay() == null && !mc.isPaused() && !时停冻结帧.处于冻结状态()
                && !客户端复刻管理器.本地玩家是否输入回放中() && !客户端复刻管理器.是否正在重放事件();
    }

    /** 窗口指针在原版将位移换成镜头转角前消费，和背包拖动共享输入单位。 */
    public static boolean 窗口移动(net.minecraft.client.MouseHandler 鼠标) {
        return 可输入() && com.v2t.puellamagi.client.heartseed.workspace.魔力开发空间.移动光标(鼠标);
    }

    /** 返回原版应保留的转向比例。瞄准、选方案、划动和甩动只分派一次。 */
    public static double 鼠标移动(LocalPlayer p, 指向移动 sample) {
        if (!sample.有效() || !可输入()) return 1;
        if (com.v2t.puellamagi.client.heartseed.workspace.魔力开发空间.光幕中()) return 1;
        if (划线 != null) {
            var pen = 划线.识别;
            pen.移动(p.getYRot(),p.getXRot(),sample).ifPresent(划线::发送);
            手势动画.采样(sample);
            return 手势镜头.转向比例(客户端配置.划动镜头.get(),p,笔迹());
        }
        if (com.v2t.puellamagi.client.heartseed.flow.临场塑造.移动(sample)) return 0;
        if (方案选择.移动(p,sample.横移())) return 0;
        if (!sample.有位移()) return 1;
        if (!按键绑定.技能修饰键.isDown() || !客户端配置.启用拖动.get()) return 手动瞄准(sample);
        var 拖动 = 抓取.按下(() -> 瞄准(p));
        if (拖动 == null || !拖动.识别.超过死区(sample,采样周期)) return 手动瞄准(sample);
        拖动.识别.采样(sample,p.getYRot(),p.getXRot());
        手势动画.采样(sample);
        var mode=拖动.定义.平移行程(p,拖动.目标)>0 ? 客户端配置.手势视角.FREE_LOOK : 客户端配置.甩动镜头.get();
        return 手势镜头.转向比例(mode,p,null);
    }

    private static boolean 跟手() {
        return 客户端配置.甩动镜头.get() == 客户端配置.手势视角.HAND_SWING;
    }

    public static int 正在拖动(ResourceLocation skill) {
        var active=抓取.当前();
        return active!=null && active.技能().equals(skill) ? active.目标 : 0;
    }

    public static 划动 笔迹() { return 划线==null ? null : 划线.识别.当前笔迹().orElse(null); }
    public static boolean 手势中() {
        return (划线!=null || 抓取.当前()!=null && 按键绑定.技能修饰键.isDown()
                && 客户端配置.启用拖动.get()) && 可输入();
    }

    public static boolean 划动中() { return 划线 != null; }
    private static boolean 允许拖动() {
        return 划线 == null && 可输入() && 客户端配置.启用拖动.get();
    }

    static void 修饰键变化(boolean held) {
        if(held) {
            if(允许拖动()) 抓取.按下(() -> 瞄准(Minecraft.getInstance().player));
        } else if(抓取.按住中()) 处理拖动(false);
    }

    /** 按刻合并手势。松键时仍提交最后一段，失焦时丢弃输入。 */
    static void tick() {
        if (划线 != null) {
            if (!可输入()) 清除全部();
            return;
        }
        boolean held = 按键绑定.技能修饰键.isDown();
        if(held || 抓取.按住中()) 处理拖动(held);
    }

    private static void 处理拖动(boolean held) {
        if (!允许拖动()) {
            松手();
            抓取.松开();
            放弃跟拍();
            return;
        }
        var p = Minecraft.getInstance().player;
        var drag=held ? 抓取.按下(() -> 瞄准(p)) : 抓取.当前();
        if(drag!=null) {
            if(!客户端技能开启缓存.获取开启集合(p.getUUID()).contains(drag.技能())
                    || !drag.定义.可继续拖动(p,drag.目标)) {
                松手();
                抓取.失效();
                放弃跟拍();
            } else 提交拖动(p,drag,held);
        }
        if(!held) {
            松手();
            抓取.松开();
        }
    }

    private static void 提交拖动(LocalPlayer p,轴 drag,boolean held) {
        double angle=跟手() ? drag.识别.每刻转角(采样周期) : 0;
        var motion=drag.定义.读取拖动(drag.识别,采样周期);
        double span=drag.定义.平移行程(p,drag.目标);
        if(持续!=null && span<=0) 松手();
        if(held && span>0 && (p.input.forwardImpulse!=0 || p.input.leftImpulse!=0))
            motion=拖动轴.合并平移(motion,p.position().subtract(p.getPosition(0)),p.getYRot(),span);
        var speed=new 拖动输入(motion,angle,客户端配置.操线响应.get().比例);
        if(!speed.有效()) return;
        if(span>0 && drag.定义.交互表().containsKey(技能交互.松手)) 持续=drag;
        网络工具.发送到服务端(技能交互请求包.拖动(drag.技能(),drag.目标,speed));
        已甩动=drag;
        手动横移=手动纵移=0;
    }

    private static 轴 瞄准(LocalPlayer p) {
        // 跟拍只负责镜头，上一轮的目标不参与新手势的拾取。
        放弃跟拍();
        for (var id : 客户端技能开启缓存.获取开启集合(p.getUUID())) {
            if (!(技能注册表.获取实例(id).orElse(null) instanceof 拖动技能 skill)) continue;
            var target = skill.拖动目标(p);
            if (target.isEmpty()) continue;
            return new 轴(skill, target.getAsInt(),
                    new 拖动轴(客户端配置.拖动起步角.get(), 客户端配置.拖动满速.get()));
        }
        return null;
    }
}
