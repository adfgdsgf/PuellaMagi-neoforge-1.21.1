package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.client.ui.界面外观.图块;
import com.v2t.puellamagi.foundation.client.ui.自适应界面;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** 星盘与子页共用素材、尺寸和点击区域。 */
abstract class 星盘页面 extends 自适应界面 {
    static final int 宽=480,高=288,横=宽/2,纵=高/2;
    static final int 金=0xffe2aa,蓝=0xa5eeff,白=0xf7f0ff,暗=0xafa8c8,红=0xff928e;
    static final 图块 天幕=new 图块(资源工具.GUI纹理("heart_seed/astral_sky"),2240,1344,0,0,2240,1344,0);
    final List<按键> 按键组=new ArrayList<>();

    星盘页面(Component 标题) { super(标题,宽,高); }

    @Override protected float 画幅占比() {return .92f;}
    @Override public boolean isPauseScreen() {return false;}

    static Component 通用(String 键) {return Component.translatable("gui.puellamagi.button."+键);}

    record 按键(int x,int y,int 宽,Component 标签,BooleanSupplier 选中,BooleanSupplier 可用,
              boolean 危险,Runnable 点击,Component 提示) {
        按键(int x,int y,int 宽,Component 标签,BooleanSupplier 选中,BooleanSupplier 可用,boolean 危险,Runnable 点击) {
            this(x,y,宽,标签,选中,可用,危险,点击,null);
        }
        boolean 命中(int a,int b) {return GUI按钮.命中检测(a,b,x,y,宽,17);}
    }

    final void 居中(GuiGraphics g,Component 文字,int x,int y,int 限宽,int 颜色) {
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,y,0);
        float 比例=Math.min(1f,(float)限宽/Math.max(1,font.width(文字)));
        pose.scale(比例,比例,1);
        g.drawCenteredString(font,文字,0,-4,颜色);
        pose.popPose();
    }

    final void 调色入口() {
        按键组.add(new 按键(宽-103,13,68,Component.translatable("mana_tint.title"),
                ()->false,()->true,false,()->minecraft.setScreen(new 魔力调色界面(this))));
    }

    final void 绘制按键(GuiGraphics g,int mx,int my) {
        for(var b:按键组) {
            boolean 可用=b.可用.getAsBoolean();
            界面外观.按钮(g,b.x,b.y,b.宽,17,b.命中(mx,my)&&可用,b.选中.getAsBoolean(),可用?1:.45f);
            GUI按钮.绘制标签(g,font,b.标签,b.x,b.y,b.宽,17,!可用?暗:b.危险?红:b.选中.getAsBoolean()?金:白);
        }
    }

    final boolean 点按(double x,double y) {
        for(var b:按键组) if(b.命中((int)x,(int)y)) {
            setFocused(null);
            if(b.可用.getAsBoolean()) b.点击.run();
            return true;
        }
        return false;
    }
}
