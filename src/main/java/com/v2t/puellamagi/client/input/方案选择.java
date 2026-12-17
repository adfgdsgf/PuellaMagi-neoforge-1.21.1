package com.v2t.puellamagi.client.input;

import com.v2t.puellamagi.api.可选方案;
import com.v2t.puellamagi.client.客户端技能开启缓存;
import com.v2t.puellamagi.client.蓄力状态管理;
import com.v2t.puellamagi.core.network.packets.c2s.面板技能请求包;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.skill.面板操作;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/** 已展开且有多份方案时才区分短按与长按。开始选择之前，鼠标仍然控制视角。 */
public final class 方案选择 {
    private static final int 展开刻数 = 5;
    private static final double 每项角度 = 9;
    private static 方案选择 当前;
    private final int 槽位,起始;
    private final 可选方案 技能;
    private final List<Integer> 方案;
    private double 游标;

    private 方案选择(int slot, Player p, 可选方案 skill, List<Integer> plans) {
        槽位=slot;
        起始=p.tickCount;
        技能=skill;
        方案=plans;
        游标=Math.max(0,plans.indexOf(skill.当前方案(p)));
    }
    public static boolean 按下(Player p,int slot) {
        if (当前 != null || !(蓄力状态管理.获取槽位技能信息(p,slot).orElse(null) instanceof 可选方案 skill)
                || !客户端技能开启缓存.获取开启集合(p.getUUID()).contains(skill.获取ID())) return false;
        var plans=skill.可用方案(p);
        if (plans.size()<2) return false;
        当前=new 方案选择(slot,p,skill,plans);
        return true;
    }
    public static void 取消() { 当前=null; }
    private boolean 展开(Player p) { return p.tickCount-起始>=展开刻数; }
    public static boolean 移动(Player p,double degrees) {
        if (当前==null || !当前.展开(p) || !Double.isFinite(degrees)) return false;
        当前.游标=Math.clamp(当前.游标+degrees/每项角度,0,当前.方案.size()-1);
        return true;
    }
    public static boolean 松开(Player p,int slot) {
        if (当前==null || 当前.槽位!=slot) return false;
        var held=当前;
        当前=null;
        if (蓄力状态管理.获取槽位技能信息(p,slot).filter(s -> s.获取ID().equals(held.技能.获取ID())).isEmpty()) return true;
        int next=held.方案.get((int)Math.round(held.游标));
        if (!held.展开(p))
            网络工具.发送到服务端(new 面板技能请求包(held.技能.获取ID(),面板操作.关闭,0));
        else if (next!=held.技能.当前方案(p))
            网络工具.发送到服务端(new 面板技能请求包(held.技能.获取ID(),面板操作.选择方案,next));
        return true;
    }
    public static void 绘制(GuiGraphics g,Player p) {
        if (当前==null || !当前.展开(p)) return;
        int x=g.guiWidth()/2-当前.方案.size()*15;
        int y=g.guiHeight()/2-44;
        for (int i=0;i<当前.方案.size();i++) {
            boolean focus=i==Math.round(当前.游标);
            界面外观.按钮(g,x,y,28,17,false,focus,1);
            界面外观.方案标记(g,x+14,y+8,当前.方案.get(i),focus ? 0xffffde9c : 0xffcbbed5);
            x+=30;
        }
    }
}
