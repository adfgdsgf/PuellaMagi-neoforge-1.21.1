package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.client.keybind.技能键解析器;
import com.v2t.puellamagi.client.蓄力状态管理;
import com.v2t.puellamagi.foundation.client.render.渲染工具;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.client.技能条目状态;
import com.v2t.puellamagi.system.skill.技能槽位数据;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;

/** 按底板、图标、冷却遮罩、蓄力和键名的顺序合成一个 HUD 槽。 */
public final class 技能槽绘制 {
    private 技能槽绘制() {}

    public static void 绘制(GuiGraphics g,Font font,Player 玩家,技能槽位数据 槽,int x,int y,int size,
                          int index,float scale,float alpha) {
        var id=槽==null || 槽.是否为空()?null:槽.获取技能ID();
        var 技能=id==null?null:技能条目状态.解析(玩家,id).orElse(null);
        var 反馈=技能槽反馈.读取(玩家,技能,id);
        float 蓄力=id!=null && 蓄力状态管理.获取蓄力槽位()==index?蓄力状态管理.获取蓄力进度():0;
        界面外观.槽位(g,x,y,size,false,反馈.点亮() || 蓄力>=1,alpha);
        if(id!=null && alpha>.1f) {
            int 档=技能==null?0:技能.获取投入档位(玩家);
            内容(g,font,反馈,x,y,size,界面外观.槽边(size),scale,alpha,档);
            绘制蓄力进度(g,x,y,size,蓄力,alpha);
        }
        var 键=技能键解析器.槽位键名(index);
        if(alpha>.5f && 键!=null) {
            界面外观.快捷键(g,font,键,x,y,size,渲染工具.调整透明度(渲染工具.颜色_浅灰,alpha),
                    渲染工具.调整透明度(渲染工具.颜色_文字阴影,alpha));
        }
    }

    static void 内容(GuiGraphics g,Font font,技能槽反馈 反馈,int x,int y,int size,int 边,float scale,float alpha,int 档) {
        文字(g,font,反馈.简记(),x,y,size,scale,渲染工具.调整透明度(反馈.字色(),alpha),档,false);
        if(反馈.状态().等待开启()) 冷却(g,font,反馈.状态().冷却(),x+边,y+边,size-2*边,scale,alpha);
    }

    private static void 文字(GuiGraphics g,Font font,String 字,int x,int y,int size,float scale,int 色,int 档,boolean 阴影) {
        g.pose().pushPose();
        g.pose().translate(x+size*.5f,y+size*.5f,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,字,-font.width(字)/2,-font.lineHeight/2,色,阴影);
        if(档>0) {
            int 宽=Math.round(size/scale);
            int 步=Math.clamp((宽-4)/档,1,3);
            int 左=-(档*步-1)/2;
            int 上=-宽/2+2;
            for(int i=0;i<Math.min(档,宽);i++) {
                int 点=左+i*步;
                g.fill(点,上,点+Math.max(1,步-1),上+1,色);
            }
        }
        g.pose().popPose();
    }

    private static void 冷却(GuiGraphics g,Font font,com.v2t.puellamagi.system.skill.技能能力.冷却条目 状态,int x,int y,int size,float scale,float alpha) {
        int 高=Math.round(size*状态.比例());
        g.pose().pushPose();
        g.pose().translate(0,0,1);
        g.fill(x,y,x+size,y+高,渲染工具.调整透明度(0x80000000,alpha));
        if(alpha>.5f) {
            g.pose().translate(0,0,1);
            文字(g,font,Integer.toString((int)Math.ceil(状态.秒数())),x,y,size,scale,渲染工具.调整透明度(0xFFFF6666,alpha),0,true);
        }
        g.pose().popPose();
    }

    private static void 绘制蓄力进度(GuiGraphics g, int x, int y, int size, float progress, float alpha) {
        if (progress <= 0) return;
        // 原画底部凹槽，右侧留给按键提示。
        int edge = 界面外观.槽边(size);
        int left = x + edge;
        int top = y + size - edge;
        int width = Math.round((size - 2 * edge) * Math.min(progress, 1f));
        int color = progress >= 1 ? 0xFFFFDC97 : progress >= 0.5f ? 0xFFFFAFCF : 0xFFC09CFF;
        g.fill(left, top, left + width, top + Math.max(1, size / 30), 渲染工具.调整透明度(color, alpha));
    }
}
