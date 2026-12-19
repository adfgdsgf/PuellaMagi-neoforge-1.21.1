package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.client.ui.自适应界面;
import com.v2t.puellamagi.core.network.packets.c2s.面板技能请求包;
import com.v2t.puellamagi.core.network.packets.c2s.魔力构型包;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.GUI输入框;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.flow.星图册;
import com.v2t.puellamagi.system.skill.面板操作;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

import static com.v2t.puellamagi.client.heartseed.画板图元.*;

public final class 星图库界面 extends 自适应界面 {
    private static final int 可见行 = 8, 行高 = 22;
    private final Screen 上页;
    private final 星图绘制 预览 = new 星图绘制(153,32,282,166);
    private final List<星图册.图页> 列表 = new ArrayList<>();
    private ResourceLocation 选中;
    private GUI输入框 查询;
    private int 首行;
    private boolean 拖滚动条;
    private long 修订 = -1, 确认至, 上次点击;

    public 星图库界面(Screen 上页,ResourceLocation 选中) {
        super(文案("library"),星图画幅.宽,星图画幅.高);
        this.上页 = 上页;
        this.选中 = 选中;
    }

    private static Component 文案(String key) { return Component.translatable("flow."+key); }

    @Override protected void init() {
        super.init();
        String 原 = 查询==null ? "" : 查询.getValue();
        查询 = addRenderableWidget(new GUI输入框(font,13,12,130,17,文案("search")));
        查询.setHint(文案("search"));
        查询.启用清空();
        查询.setValue(原);
        查询.setResponder(v -> 刷新(false));
        if (选中.equals(星图册.基础())) 选中 = 星图册.当前(minecraft.player);
        刷新(true);
    }

    private void 刷新(boolean 定位) {
        var 册 = 星图册.读取(minecraft.player);
        修订 = 册.修订();
        String 关键词 = 查询.getValue().strip().toLowerCase(Locale.ROOT);
        列表.clear();
        for (var 页 : 册.全部().reversed())
            if (页.名称().toLowerCase(Locale.ROOT).contains(关键词)) 列表.add(页);
        int i = 0;
        while (i<列表.size() && !列表.get(i).编号().equals(选中)) i++;
        if (i==列表.size() || !定位) i=0;
        首行 = Math.clamp(i-可见行/2,0,Math.max(0,列表.size()-可见行));
        选中 = 列表.isEmpty() ? 星图册.基础() : 列表.get(i).编号();
        确认至 = 上次点击 = 0;
    }

    @Override public void tick() {
        var 册 = 星图册.读取(minecraft.player);
        if (修订 != 册.修订()) {
            选中 = 星图册.当前(minecraft.player);
            刷新(true);
        }
    }

    private int 行(int x,int y) {
        if (!GUI按钮.命中检测(x,y,13,34,130,可见行*行高)) return -1;
        int i = 首行+(y-34)/行高;
        return i<列表.size() ? i : -1;
    }

    private enum 操作 {
        新建(13,63,"new"), 返回(80,63,"back"), 删除(153,62,"remove"), 编辑(303,62,"open"), 选用(371,64,"use");
        final int 左, 宽;
        final String 名;
        操作(int 左,int 宽,String 名) { this.左=左; this.宽=宽; this.名=名; }
    }

    @Override protected void 绘制页面(GuiGraphics g,int x,int y,float partial) {
        界面外观.主面板(g,0,0,版宽,版高);
        g.drawCenteredString(font,title,294,15,亮);
        查询.render(g,x,y,partial);
        var 册 = 星图册.读取(minecraft.player);
        var 当前 = 星图册.当前(minecraft.player);
        for (int i=首行;i<Math.min(列表.size(),首行+可见行);i++) {
            var 页 = 列表.get(i);
            int top=34+(i-首行)*行高;
            界面外观.按钮(g,13,top,130,20,行(x,y)==i,页.编号().equals(选中),1);
            if (当前.equals(页.编号())) 菱形(g,21,top+10,2,金);
            GUI按钮.绘制标签(g,font,Component.literal(页.名称()),24,top,114,20,当前.equals(页.编号()) ? 金 : 0xffece2ff);
        }
        if (列表.size()>可见行) {
            int 高=行高*可见行;
            int 长=Math.max(6,高*可见行/列表.size());
            int 起=34+(高-长)*首行/(列表.size()-可见行);
            g.fill(146,34,147,34+高,0xff46375c);
            g.fill(145,起,148,起+长,0xffb293cf);
        }
        var 图 = 册.构型(选中);
        预览.绘制(g,font,图,星图绘制.指向.空,-1,false,-1,null,-1,-1);
        var 标题 = 列表.isEmpty() ? 文案("empty") : Component.literal(册.名册().getOrDefault(选中,""));
        g.drawCenteredString(font,标题,294,204,当前.equals(选中) ? 金 : 亮);
        for (var 键 : 操作.values()) {
            boolean 危险 = 键==操作.删除 && 确认至>Util.getMillis();
            GUI按钮.绘制(g,font,键.左,220,键.宽,17,文案(危险 ? "confirm" : 键.名),x,y,危险,
                    键==操作.新建 || 键==操作.返回 || !列表.isEmpty() && (键!=操作.选用 || 图.路().可用()));
        }
    }

    private void 执行(操作 动作) {
        if (动作==操作.返回) { onClose(); return; }
        if (动作==操作.新建) {
            minecraft.setScreen(new 魔力构型界面(this,星图册.基础()));
            return;
        }
        if (列表.isEmpty()) return;
        if (动作==操作.编辑) minecraft.setScreen(new 魔力构型界面(this,选中));
        if (动作==操作.删除) {
            if (确认至>Util.getMillis()) {
                网络工具.发送到服务端(new 魔力构型包(选中,"",Optional.empty()));
                确认至=0;
            } else 确认至=Util.getMillis()+3000;
        }
        if (动作==操作.选用 && 星图册.读取(minecraft.player).构型(选中).路().可用()) {
            网络工具.发送到服务端(new 面板技能请求包(选中,面板操作.选用变体,0));
            onClose();
        }
    }

    private void 滚到(int y) {
        int 高=行高*可见行;
        int 长=Math.max(6,高*可见行/列表.size());
        int 末行=列表.size()-可见行;
        首行=Math.clamp(Math.round((y-34-长*.5f)*末行/(高-长)),0,末行);
    }

    @Override protected boolean 拖动页面(double a,double b,int button,double dx,double dy) {
        if (拖滚动条) {
            滚到((int)Math.floor(b));
            return true;
        }
        return super.拖动页面((int)Math.floor(a),(int)Math.floor(b),button,dx,dy);
    }

    @Override protected boolean 松开页面(double a,double b,int button) {
        拖滚动条=false;
        return super.松开页面((int)Math.floor(a),(int)Math.floor(b),button);
    }

    @Override protected boolean 点击页面(double a,double b,int button) {
        int x=(int)Math.floor(a),y=(int)Math.floor(b);
        if (button!=0) return false;
        if (列表.size()>可见行 && GUI按钮.命中检测(x,y,143,34,8,行高*可见行)) {
            拖滚动条=true;
            滚到(y);
            return true;
        }
        for (var 键 : 操作.values()) if (GUI按钮.命中检测(x,y,键.左,220,键.宽,17)) {
            执行(键);
            return true;
        }
        确认至=0;
        int 行=行(x,y);
        if (行<0) {
            if (预览.在内(x,y)) return true;
            return super.点击页面(x,y,button);
        }
        setFocused(null);
        var id = 列表.get(行).编号();
        long 现在=Util.getMillis();
        boolean 双击=选中.equals(id) && 现在-上次点击<300;
        选中=id;
        上次点击=现在;
        if (双击) 执行(操作.选用);
        return true;
    }

    @Override protected boolean 滚动页面(double a,double b,double dx,double dy) {
        if (dy==0) return false;
        首行=Math.clamp(首行-(int)Math.signum(dy)*3,0,Math.max(0,列表.size()-可见行));
        return true;
    }

    @Override public void onClose() { minecraft.setScreen(上页); }
    @Override public boolean isPauseScreen() { return false; }
}
