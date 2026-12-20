package com.v2t.puellamagi.client.heartseed.flow;

import com.v2t.puellamagi.client.蓄力状态管理;
import com.v2t.puellamagi.client.timestop.时停冻结帧;
import com.v2t.puellamagi.core.network.packets.c2s.临场塑造包;
import com.v2t.puellamagi.core.network.packets.c2s.技能按下请求包;
import com.v2t.puellamagi.core.network.packets.c2s.技能松开请求包;
import com.v2t.puellamagi.foundation.geometry.平面运笔;
import com.v2t.puellamagi.foundation.geometry.截面笔迹;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.绘制平面;
import com.v2t.puellamagi.foundation.input.指向移动;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.flow.临场造型;
import com.v2t.puellamagi.system.heartseed.flow.布置空间;
import com.v2t.puellamagi.system.heartseed.flow.塑造过程.操作;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 基础魔力点按沿用原技能，长按期间按世界刻提交最近的可用轮廓。 */
public final class 临场塑造 {
    public record 预览(Vec3 原点,球组 形,布置空间 空间,boolean 有效,绘制平面 平面) {}
    private static final int 起笔刻数=4;
    private static final double 空中深度=3;
    private static 临场塑造 当前;
    private static long 下个编号;
    private final long 编号=++下个编号;
    private final int 槽位,开始;
    private final Player 玩家;
    private final 绘制平面 平面;
    private final 平面运笔 运笔;
    private final 截面笔迹 笔迹=new 截面笔迹();
    private double 半径=魔力造型.初始半径;
    private double 横移,纵移;
    private 临场造型 造型,可用稿,已发;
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
        运笔=平面运笔.取(平面,眼,方向,Vec3.directionFromRotation(0,p.getYRot()+90),半径,深度);
    }

    private static boolean 基础槽(Player p,int slot) {
        return 蓄力状态管理.获取槽位技能ID(p,slot).filter(魔力技能.INSTANCE.获取ID()::equals).isPresent();
    }

    public static boolean 按下(Player p,int slot) {
        if(当前!=null || !Minecraft.getInstance().options.getCameraType().isFirstPerson()
                || !基础槽(p,slot) || 蓄力状态管理.技能是否开启(p,魔力技能.INSTANCE)) return false;
        当前=new 临场塑造(p,slot);
        return true;
    }

    private boolean 起笔() {return 玩家.tickCount-开始>=起笔刻数;}
    private boolean 可用() {
        var mc=Minecraft.getInstance();
        return !已放弃 && mc.player==玩家 && 玩家.isAlive() && !玩家.isSpectator() && mc.getCameraEntity()==玩家
                && mc.screen==null && mc.getOverlay()==null && mc.isWindowActive() && !时停冻结帧.处于冻结状态()
                && mc.options.getCameraType().isFirstPerson() && 基础槽(玩家,槽位);
    }

    public static boolean 绘制中() {return 当前!=null && 当前.起笔() && 当前.可用() && 当前.材料!=null;}

    public static boolean 移动(指向移动 移动) {
        if(当前==null || !当前.可用()) return false;
        当前.横移+=移动.横移();
        当前.纵移+=移动.纵移();
        return true;
    }

    public static boolean 调粗细(double 步) {
        if(当前==null || !当前.可用() || !Double.isFinite(步)) return false;
        当前.半径=Math.clamp(当前.半径*Math.pow(1.2,步),魔力造型.最细,魔力造型.最粗);
        return true;
    }

    private void 记录() {
        var 点=运笔.落点(横移,纵移,半径-魔力造型.初始半径);
        落点有效=笔迹.试续(点,半径,魔力造型.最大跨度,魔力造型.最大行程,this::试放);
        if(落点有效) 可用稿=造型;
    }

    private boolean 试放() {
        var 控制点=笔迹.轮廓(魔力造型.最大点数);
        if(控制点.isEmpty()) return false;
        var 稿=临场造型.取(控制点);
        if(!稿.equals(造型)) {
            造型=稿;
            材料=稿.展开();
            空间=null;
        }
        if(空间==null || 检查刻!=玩家.tickCount) {
            空间=布置空间.续接(玩家,稿.原点(),材料);
            检查刻=玩家.tickCount;
        }
        return 稿.形().有效() && 空间.可用();
    }

    public static 预览 取样(Camera 相机) {
        if(当前==null || 相机.isDetached() || !当前.可用()) return null;
        var 笔=当前;
        笔.记录();
        if(!笔.起笔()) return null;
        return new 预览(笔.造型.原点(),笔.材料,笔.空间,笔.落点有效,笔.平面);
    }

    private void 提交(boolean 收笔) {
        if(可用稿==null) return;
        boolean 修改=!可用稿.equals(已发);
        if(!修改 && !收笔) return;
        if(已发==null) 发送(操作.起笔,可用稿);
        else if(修改 && !收笔) 发送(操作.续笔,可用稿);
        if(收笔) 发送(操作.收笔,已发!=null && 修改 ? 可用稿 : null);
        已发=可用稿;
    }

    private void 发送(操作 动作,临场造型 稿) {
        var mc=Minecraft.getInstance();
        if(mc.player==玩家 && mc.getConnection()!=null)
            网络工具.发送到服务端(new 临场塑造包(槽位,编号,动作,Optional.ofNullable(稿)));
    }

    public static void 推进(Player p) {
        if(当前==null || 当前.已放弃) return;
        if(p!=当前.玩家 || !当前.可用()) {
            当前.结束(false);
            return;
        }
        if(当前.起笔()) {
            当前.记录();
            当前.提交(false);
        }
    }

    private void 结束(boolean 撤销) {
        if(!已放弃 && 已发!=null) 发送(撤销?操作.撤销:操作.收笔,null);
        已放弃=true;
    }
    public static void 取消() {
        if(当前!=null) 当前.结束(false);
        当前=null;
    }
    public static boolean 放弃() {
        if(当前==null || 当前.已放弃) return false;
        当前.结束(true);
        return true;
    }

    public static boolean 松开(Player p,int slot) {
        if(当前==null || 当前.槽位!=slot) return false;
        var 笔=当前;
        当前=null;
        if(!笔.可用() || p!=笔.玩家) {
            笔.结束(false);
            return true;
        }
        if(!笔.起笔()) {
            网络工具.发送到服务端(new 技能按下请求包(slot,false));
            网络工具.发送到服务端(new 技能松开请求包(slot));
        } else if(笔.可用稿!=null) 笔.提交(true);
        else p.displayClientMessage(Component.translatable("mana_flow.obstructed"),true);
        return true;
    }
}
