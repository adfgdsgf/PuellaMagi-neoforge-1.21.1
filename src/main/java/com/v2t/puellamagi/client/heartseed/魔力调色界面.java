package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.network.packets.c2s.魔力调色包;
import com.v2t.puellamagi.foundation.client.ui.GUI输入框;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.system.heartseed.enhance.强化分配;
import com.v2t.puellamagi.system.heartseed.enhance.强化状态;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import java.awt.Color;
import java.util.Locale;

/** 色样仅在保存时上行。调色过程中直接使用人偶的同一套光层。 */
public final class 魔力调色界面 extends 星盘页面 {
    private static final int 左=257,上=75,边=142,底=上+98,色带=底+9;
    private final Screen 上页;
    private final 强化过渡 显影=new 强化过渡();
    private final long 起时=Util.getMillis();
    private final float[] 分量=new float[3];
    private 魔力底色 色;
    private GUI输入框 输入;
    private boolean 回写;
    private enum 区域 {色相,明暗}
    private 区域 拖动;

    public 魔力调色界面(Screen 上页) {
        super(Component.translatable("mana_tint.title"));
        this.上页=上页;
    }

    @Override protected void init() {
        super.init();
        拖动=null;
        输入=addRenderableWidget(new GUI输入框(font,左+31,207,80,18,Component.literal("#RRGGBB")));
        输入.setMaxLength(7);
        输入.setFilter(v->v.matches("#?[0-9a-fA-F]{0,6}"));
        输入.setResponder(v->{
            if(!回写 && 有效()) 读取(new 魔力底色(Integer.parseInt(v.replace("#",""),16)));
        });
        输入.状态(this::有效,()->false);
        读取(色==null?魔力底色.读取(minecraft.player):色);
        更新色号();
        addRenderableWidget(重置按钮.全部(40,高-37,()->{读取(魔力底色.默认);更新色号();}));
        按键组.clear();
        按键组.add(new 按键(宽-132,高-37,48,通用("cancel"),()->false,()->true,false,this::onClose));
        按键组.add(new 按键(宽-80,高-37,48,通用("save"),()->false,this::有效,false,this::保存));
    }

    private void 保存() {
        if(!色.equals(魔力底色.读取(minecraft.player))) 网络工具.发送到服务端(new 魔力调色包(色.值()));
        onClose();
    }
    private boolean 有效() {return 输入.getValue().replace("#","").length()==6;}
    private void 读取(魔力底色 值) {
        色=值;
        int rgb=色.值();
        Color.RGBtoHSB(rgb>>16,rgb>>8&255,rgb&255,分量);
    }
    private void 更新色号() {
        回写=true;
        try {输入.setValue(String.format(Locale.ROOT,"#%06X",色.值()));}
        finally {回写=false;}
    }
    private void 取色(double x,double y) {
        float 横比=(float)Math.clamp((x-左)/(边-1),0.,1.);
        if(拖动==区域.色相) 分量[0]=横比;
        else {
            分量[1]=横比;
            分量[2]=1-(float)Math.clamp((y-上)/(底-上-1),0.,1.);
        }
        色=new 魔力底色(Color.HSBtoRGB(分量[0],分量[1],分量[2])&0xffffff);
        更新色号();
    }
    @Override protected boolean 点击页面(double x,double y,int 键) {
        if(键==0) {
            拖动=null;
            if(点按(x,y)) return true;
            if(x>=左 && x<左+边) {
                if(y>=上 && y<底) 拖动=区域.明暗;
                if(y>=色带 && y<色带+11) 拖动=区域.色相;
                if(拖动!=null) {setFocused(null);取色(x,y);return true;}
            }
        }
        return super.点击页面(x,y,键);
    }
    @Override protected boolean 拖动页面(double x,double y,int 键,double dx,double dy) {
        if(键==0 && 拖动!=null) {取色(x,y);return true;}
        return super.拖动页面(x,y,键,dx,dy);
    }
    @Override protected boolean 松开页面(double x,double y,int 键) {
        if(键==0 && 拖动!=null) {拖动=null;return true;}
        return super.松开页面(x,y,键);
    }
    @Override public void onClose() { minecraft.setScreen(上页); }
    @Override public boolean keyPressed(int 键,int 扫描,int 修饰) {
        if(有效() && (键==GLFW.GLFW_KEY_ENTER || 键==GLFW.GLFW_KEY_KP_ENTER)) {保存();return true;}
        return super.keyPressed(键,扫描,修饰);
    }

    @Override protected void 绘制页面(GuiGraphics g,int x,int y,float 帧) {
        double 时=(Util.getMillis()-起时)/50.;
        天幕.显示(g,0,0,宽,高,1,1);
        居中(g,title,横,28,152,金);
        显影.转至(new 强化状态(强化分配.全身,2),时);
        强化调配界面.显示分配(g,minecraft.player,151,纵,181,12,显影,时,色);
        g.fill(左-2,上-2,左+边+2,底+2,0xb5f4cb8a);
        for(int i=0;i<边;i++){
            float 比=(float)i/(边-1);
            g.fillGradient(左+i,上,左+i+1,底,Color.HSBtoRGB(分量[0],比,1),0xff000000);
            g.fill(左+i,色带,左+i+1,色带+11,Color.HSBtoRGB(比,1,1));
        }
        int u=左+Math.round(分量[1]*(边-1)),v=上+Math.round((1-分量[2])*(底-上-1));
        画板图元.弧(g,u,v,5,5,0,Math.TAU,0xff20142f);
        画板图元.弧(g,u,v,4,4,0,Math.TAU,0xffffffff);
        int 色相=左+Math.round(分量[0]*(边-1));
        画板图元.菱形(g,色相,色带-1,3,0xffffdb9d);
        画板图元.菱形(g,色相,色带+11,3,0xffffdb9d);
        画板图元.菱形(g,左+17,216,6,0xff000000|金);
        画板图元.菱形(g,左+17,216,5,0xff000000|色.值());
        for(var 控件:renderables) 控件.render(g,x,y,帧);
        绘制按键(g,x,y);
    }
}
