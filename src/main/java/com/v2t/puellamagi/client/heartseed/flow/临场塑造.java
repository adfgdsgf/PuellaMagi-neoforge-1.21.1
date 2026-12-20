package com.v2t.puellamagi.client.heartseed.flow;

import com.v2t.puellamagi.client.蓄力状态管理;
import com.v2t.puellamagi.client.timestop.时停冻结帧;
import com.v2t.puellamagi.core.network.packets.c2s.临场塑造包;
import com.v2t.puellamagi.core.network.packets.c2s.技能按下请求包;
import com.v2t.puellamagi.core.network.packets.c2s.技能松开请求包;
import com.v2t.puellamagi.foundation.geometry.截面笔迹;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.绘制平面;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.flow.临场造型;
import com.v2t.puellamagi.system.heartseed.flow.布置空间;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 基础魔力未展开时，点按沿用原技能，按住直接在世界中塑造。松手前只产生本地预览。 */
public final class 临场塑造 {
    public record 预览(Vec3 原点,球组 形,布置空间 空间,boolean 有效) {}
    private static final int 起笔刻数=4;
    private static final double 空中深度=3;
    private static 临场塑造 当前;
    private final int 槽位,开始;
    private final Player 玩家;
    private final 绘制平面 平面;
    private final 截面笔迹 笔迹=new 截面笔迹();
    private double 半径=魔力造型.初始半径;
    private 临场造型 造型;
    private 球组 材料;
    private 布置空间 空间;
    private boolean 已放弃,落点有效;
    private int 检查刻=-1;

    private 临场塑造(Player p,int slot) {
        玩家=p;
        槽位=slot;
        开始=p.tickCount;
        var 眼=p.getEyePosition();
        var 方向=p.getLookAngle();
        double 深度=Math.min(空中深度,布置空间.射程());
        var 碰=p.level().clip(new ClipContext(眼,眼.add(方向.scale(深度*2)),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        平面=碰.getType()==HitResult.Type.BLOCK
                ? new 绘制平面(碰.getLocation(),Vec3.atLowerCornerOf(碰.getDirection().getNormal()),true)
                : 绘制平面.空中(眼,方向,深度);
        记录(眼,方向);
    }

    private static boolean 基础槽(Player p,int slot) {
        return 蓄力状态管理.获取槽位技能ID(p,slot).filter(魔力技能.INSTANCE.获取ID()::equals).isPresent();
    }

    public static boolean 按下(Player p,int slot) {
        if(当前!=null || !Minecraft.getInstance().options.getCameraType().isFirstPerson() || !基础槽(p,slot) || 蓄力状态管理.技能是否开启(p,魔力技能.INSTANCE)) return false;
        当前=new 临场塑造(p,slot);
        return true;
    }

    private boolean 起笔() {return 玩家.tickCount-开始>=起笔刻数;}
    private boolean 可用() {
        var mc=Minecraft.getInstance();
        return !已放弃 && mc.player==玩家 && 玩家.isAlive() && !玩家.isSpectator() && mc.getCameraEntity()==玩家
                && mc.screen==null && mc.getOverlay()==null && mc.isWindowActive() && !时停冻结帧.处于冻结状态()
                && 基础槽(玩家,槽位) && !蓄力状态管理.技能是否开启(玩家,魔力技能.INSTANCE);
    }

    public static void 取消() {当前=null;}
    public static boolean 放弃() {
        if(当前==null || 当前.已放弃) return false;
        当前.已放弃=true;
        return true;
    }

    public static boolean 调粗细(double 步) {
        if(当前==null || !当前.可用() || !Double.isFinite(步)) return false;
        当前.半径=Math.clamp(当前.半径*Math.pow(1.2,步),魔力造型.最细,魔力造型.最粗);
        return true;
    }

    private void 记录(Vec3 眼,Vec3 方向) {
        var 点=平面.投影(眼,方向,半径,布置空间.射程());
        落点有效=点.isPresent() && 笔迹.试续(点.get(),半径,魔力造型.最大跨度,魔力造型.最大行程,this::试放);
    }

    private boolean 试放() {
        var 稿=临场造型.取(笔迹.轮廓(魔力造型.最大点数));
        if(!稿.equals(造型)) {
            造型=稿;
            材料=稿.展开();
            空间=null;
        }
        if(空间==null || 检查刻!=玩家.tickCount) {
            空间=布置空间.检查(玩家,稿.原点(),材料);
            检查刻=玩家.tickCount;
        }
        return 稿.形().有效() && 空间.可用();
    }

    public static 预览 取样(Camera 相机) {
        if(当前==null) return null;
        if(!当前.可用() || 相机.isDetached()) {
            当前.已放弃=true;
            return null;
        }
        var 笔=当前;
        笔.记录(相机.getPosition(),new Vec3(相机.getLookVector()));
        if(!笔.起笔() || 笔.造型==null) return null;
        return new 预览(笔.造型.原点(),笔.材料,笔.空间,笔.落点有效);
    }

    public static boolean 松开(Player p,int slot) {
        if(当前==null || 当前.槽位!=slot) return false;
        var 笔=当前;
        当前=null;
        if(!笔.可用() || p!=笔.玩家) return true;
        if(!笔.起笔()) {
            网络工具.发送到服务端(new 技能按下请求包(slot,false));
            网络工具.发送到服务端(new 技能松开请求包(slot));
        } else if(!笔.落点有效) {
            String 键=笔.空间!=null && !笔.空间.可用() ? "mana_flow.obstructed" : "mana_flow.outside";
            p.displayClientMessage(Component.translatable(键),true);
        } else {
            网络工具.发送到服务端(new 临场塑造包(slot,笔.造型.原点(),笔.造型.形()));
        }
        return true;
    }
}
