package com.v2t.puellamagi.client.heartseed.flow;

import com.v2t.puellamagi.client.蓄力状态管理;
import com.v2t.puellamagi.client.timestop.时停冻结帧;
import com.v2t.puellamagi.core.network.packets.c2s.临场塑造包;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.绘制平面;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.flow.临场造型;
import com.v2t.puellamagi.system.heartseed.flow.布置空间;
import com.v2t.puellamagi.system.heartseed.flow.塑造过程.操作;
import com.v2t.puellamagi.system.heartseed.flow.魔力放置;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.heartseed.flow.魔力选取;
import com.v2t.puellamagi.system.heartseed.flow.雾群快照;
import com.v2t.puellamagi.client.keybind.按键绑定;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 一次按住对应一次放置。按键和世界刻提交变更，绘制只读取预览，不接管视角。 */
public final class 临场塑造 {
    public record 预览(Vec3 原点,球组 形,布置空间 空间,boolean 有效,绘制平面 平面) {}
    private static final int 点按刻数=5;
    private static 临场塑造 当前;
    private static 魔力选取 悬停;
    private final long 编号=魔力放置.新编号();
    private final 魔力选取 命中;
    private final long 目标;
    private final int 起始刻;
    private final Vec3 初向;
    private boolean 拖过;
    private double 高差,滚动;
    private final int 槽位;
    private final Player 玩家;
    private final 魔力放置 放置;
    private final 方块碰撞 场景;
    private 临场造型 已发;
    private 预览 显示;
    private boolean 已放弃;

    private 临场塑造(Player p,int slot) {
        玩家=p;
        槽位=slot;
        场景=new 方块碰撞(p);
        命中=魔力选取.瞄准(p);
        目标=命中==null?编号:命中.编号();
        起始刻=p.tickCount;
        初向=p.getLookAngle();
        放置=命中==null ? 魔力放置.瞄准(p) : 魔力放置.接手(命中,p.getEyePosition(),初向);
    }

    private static boolean 基础槽(Player p,int slot) {
        return 蓄力状态管理.获取槽位技能ID(p,slot).filter(魔力技能.INSTANCE.获取ID()::equals).isPresent();
    }

    public static boolean 按下(Player p,int slot,boolean 删除) {
        if(!基础槽(p,slot)) return false;
        if(当前!=null) return true;
        var 笔=new 临场塑造(p,slot);
        if(!笔.可用()) return true;
        当前=笔;
        if(删除) {
            if(笔.命中!=null) 笔.发送(操作.移除,null);
            笔.已放弃=true;
        } else if(笔.命中==null) 笔.更新(笔.放置.点放());
        else 笔.发送(操作.选取,null);
        return true;
    }

    private boolean 可用() {
        var mc=Minecraft.getInstance();
        return !已放弃 && mc.player==玩家 && 玩家.isAlive() && !玩家.isSpectator() && mc.getCameraEntity()==玩家
                && mc.screen==null && mc.getOverlay()==null && mc.isWindowActive() && !时停冻结帧.处于冻结状态()
                && 基础槽(玩家,槽位);
    }

    public static 魔力选取 选中() {return 当前==null ? 悬停 : 当前.已放弃 ? null : 当前.命中;}

    public static boolean 升降(double 步) {
        var 笔=当前;
        if(笔==null || !笔.可用() || !Double.isFinite(步) || 笔.命中!=null && !笔.命中.可延展()) return false;
        笔.滚动+=步;
        笔.拖过=true;
        return true;
    }
    public static boolean 正在调整(long id) {return 当前!=null && 当前.目标==id && 绘制中();}
    public static boolean 绘制中() {return 取样()!=null;}
    public static 预览 取样() {return 当前==null || !当前.可用() ? null : 当前.显示;}

    private void 更新(临场造型 稿) {
        if(稿.equals(已发) && 显示.有效()) return;
        var 形=稿.展开();
        boolean 起手=命中==null && 已发==null;
        var 空间=起手?布置空间.检查(玩家,稿.原点(),形):布置空间.续接(玩家,目标,稿.原点(),形);
        boolean 可放=空间.可用() && (!起手 || 稿.有效(玩家.getEyePosition(),布置空间.射程()));
        显示=new 预览(稿.原点(),形,空间,可放,放置.延展().平面());
        if(!可放 || 稿.equals(已发)) return;
        发送(命中==null && 已发==null ? 操作.起笔 : 操作.续笔,稿);
        已发=稿;
    }

    private void 发送(操作 动作,临场造型 稿) {
        var mc=Minecraft.getInstance();
        if(mc.player==玩家 && mc.getConnection()!=null)
            网络工具.发送到服务端(new 临场塑造包(槽位,编号,动作,Optional.ofNullable(稿),目标,放置.延展().平面().法向()));
    }

    public static void 推进(Player p) {
        var 笔=当前;
        悬停=null;
        if(笔==null) {
            if(!雾群快照.读取(p).各团().isEmpty()) {
                for(int i=0;i<按键绑定.技能键.length;i++) if(基础槽(p,i)) {
                    悬停=魔力选取.瞄准(p);
                    break;
                }
            }
            return;
        }
        if(笔.已放弃) return;
        if(p!=笔.玩家 || !笔.可用()) {
            笔.结束(false);
            return;
        }
        if(笔.命中==null && 笔.已发==null) {
            笔.更新(笔.放置.点放());
            return;
        }
        if(笔.命中!=null) {
            if(!笔.拖过 && 笔.初向.distanceToSqr(p.getLookAngle())<1e-5) return;
            笔.拖过=true;
            if(!笔.命中.可延展()) return;
        }
        if(笔.滚动!=0) {
            var 轴=笔.放置.延展();
            var 末=笔.已发==null ? 轴.起点().add(轴.初始向量()) :
                    笔.已发.原点().add(笔.已发.形().截点().getLast().偏移());
            笔.高差+=笔.放置.可升降(末,笔.滚动,笔.场景);
            笔.滚动=0;
        }
        笔.放置.延至(p.getEyePosition(),p.getLookAngle(),笔.场景,笔.高差,魔力放置.可延展(p,笔.目标)).ifPresent(笔::更新);
    }

    private void 结束(boolean 撤销) {
        if(!已放弃 && (已发!=null || 命中!=null))
            发送(撤销 && 已发!=null ? 操作.撤销 : 操作.收笔,null);
        已放弃=true;
    }

    public static void 取消() {
        if(当前!=null) 当前.结束(false);
        当前=null;
        悬停=null;
    }

    public static boolean 放弃() {
        if(当前==null || !当前.可用()) return false;
        当前.结束(true);
        return true;
    }

    public static boolean 松开(Player p,int slot) {
        if(当前==null || 当前.槽位!=slot) return false;
        if(当前.可用() && 当前.已发==null) {
            if(当前.命中==null) p.displayClientMessage(Component.translatable("mana_flow.obstructed"),true);
            else if(!当前.拖过 && p.tickCount-当前.起始刻<=点按刻数) {
                当前.发送(操作.叠放,null);
                当前.已放弃=true;
            }
        }
        取消();
        return true;
    }
}
