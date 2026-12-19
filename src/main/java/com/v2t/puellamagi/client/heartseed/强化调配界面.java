package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.client.gui.component.心之种仪表;
import com.v2t.puellamagi.client.transformation.preview.模型预览;
import com.v2t.puellamagi.core.network.packets.c2s.强化方案包;
import com.v2t.puellamagi.foundation.client.ui.GUI输入框;
import com.v2t.puellamagi.foundation.client.ui.风味引文;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.system.heartseed.enhance.强化状态;
import com.v2t.puellamagi.foundation.geometry.预览视角;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.heartseed.开华阶段;
import com.v2t.puellamagi.system.heartseed.enhance.强化分配;
import com.v2t.puellamagi.system.heartseed.enhance.强化分配.部位;
import com.v2t.puellamagi.system.heartseed.enhance.强化方案;
import com.v2t.puellamagi.system.skill.技能条目;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import java.util.List;
import java.util.Optional;

import static com.v2t.puellamagi.client.heartseed.画板图元.*;
import static java.lang.Math.*;

/** 直接点人偶或旁边的星纹。两处使用同一组部位与选择状态。 */
public final class 强化调配界面 extends 星盘页面 {
    private static final int 身高=182,胸=纵-身高*5/32;
    private final Screen 上页;
    private final ResourceLocation 编号;
    private final boolean 新建;
    private final String 初名;
    private GUI输入框 名称;
    private 强化分配 方案;
    private boolean 确认;
    private final 强化过渡 显影=new 强化过渡();
    private final long 起时=Util.getMillis();

    private static Component 文(String 键,Object... 值) {return Component.translatable("mana_design."+键,值);}
    public 强化调配界面(Screen 上页,ResourceLocation 编号,String 初名) {
        super(Component.translatable("enhance.edit"));
        this.上页=上页;
        this.编号=编号;
        this.初名=初名;
        新建=编号.equals(基础技能.身体强化.获取ID());
    }

    @Override protected void init() {
        super.init();
        var 名册=强化方案.读取(minecraft.player);
        if(方案==null) 方案=强化方案.查询(minecraft.player,编号);
        var 文本=名称==null?名册.名册().getOrDefault(编号,初名):名称.getValue();
        名称=addRenderableWidget(new GUI输入框(font,横-64,12,128,18,文("name")));
        名称.setMaxLength(技能条目.名称长度);
        名称.setValue(文本);
        名称.setHint(文("name"));
        名称.启用清空();
        名称.状态(this::可存,()->false);
        布局();
    }

    private String 取名() {return 名称.getValue().isBlank()?方案.名称().getString():名称.getValue().strip();}
    private boolean 可存() {return 强化方案.读取(minecraft.player).可命名(编号,取名());}
    private void 提交(boolean 删除) {
        网络工具.发送到服务端(new 强化方案包(编号,取名(),删除?Optional.empty():Optional.of(方案)));
        minecraft.setScreen(上页 instanceof 魔力构思界面 构思?构思.返回页():上页);
    }
    private void 布局() {
        按键组.clear();
        名称.active=!确认;
        if(确认) {
            按键组.add(new 按键(横-72,纵+9,68,通用("cancel"),()->false,()->true,false,this::onClose));
            按键组.add(new 按键(横+4,纵+9,68,文("confirm"),()->false,()->true,true,()->提交(true)));
            return;
        }
        if(!新建) 按键组.add(new 按键(40,高-37,49,文("delete"),()->false,()->true,true,()->{确认=true;布局();}));
        调色入口();
        按键组.add(new 按键(宽-132,高-37,48,通用("cancel"),()->false,()->true,false,this::onClose));
        按键组.add(new 按键(宽-80,高-37,48,通用("save"),()->false,this::可存,false,()->提交(false)));
    }
    @Override public void onClose() {
        if(确认) {确认=false;布局();}
        else minecraft.setScreen(上页);
    }

    static void 人偶(GuiGraphics g,AbstractClientPlayer 人,int x,int y,int 高度,int 径) {
        人偶(g,人,x,y,高度,径,null);
    }
    private static void 人偶(GuiGraphics g,AbstractClientPlayer 人,int x,int y,int 高度,int 径,
                           com.v2t.puellamagi.client.transformation.model.随身光层 光) {
        模型预览.人偶(g,人,new 预览视角(0,0),x,y,高度,1,光);
        g.pose().pushPose();
        g.pose().translate(0,0,215);
        心之种仪表.绘制种子(g,开华阶段.当前(人),x,y-高度*5/32,径);
        g.pose().popPose();
    }

    static void 显示分配(GuiGraphics g,AbstractClientPlayer 人,int x,int y,int 高度,int 径,强化过渡 显影,double 时,魔力底色 色) {
        人偶(g,人,x,y,高度,径,强化辉纹.预览(显影,时,色));
        魔力光绘.预览(g,x,y,高度,画->{画.调色(色);强化流光.预览(画,显影,时);});
    }

    private record 星位(部位 区,int x,int y,int 偏,int 高度) {
        boolean 命中(double a,double b) {
            if(abs(x-a)<=32 && abs(y-b)<=14) return true;
            return abs(abs(a-横)-偏)<=(区==部位.躯干?13:11) && abs(b-高度)<=(区==部位.双腿?32:21);
        }
    }
    private static final List<星位> 星环=List.of(
            new 星位(部位.双臂,横-99,纵-12,23,纵+1),
            new 星位(部位.躯干,横+99,纵-12,0,纵+2),
            new 星位(部位.双腿,横-82,纵+56,10,纵+61));
    private static boolean 全身(double x,double y) {return hypot(x-横,y-胸)<14;}
    private void 选取(强化分配 新) {
        方案=新;
        setFocused(null);
    }
    @Override protected boolean 点击页面(double x,double y,int 键) {
        if(键==0) {
            if(点按(x,y)) return true;
            if(确认) return true;
            if(全身(x,y)) {选取(强化分配.全身);return true;}
            for(var 星:星环) if(星.命中(x,y)) {选取(方案.切换(星.区));return true;}
        }
        return 确认 || super.点击页面(x,y,键);
    }

    @Override public boolean keyPressed(int 键,int 扫描,int 修饰) {
        if(确认) {
            if(键==GLFW.GLFW_KEY_ESCAPE) onClose();
            return true;
        }
        if((键==GLFW.GLFW_KEY_ENTER || 键==GLFW.GLFW_KEY_KP_ENTER) && 可存()) {提交(false);return true;}
        return super.keyPressed(键,扫描,修饰);
    }

    @Override protected void 绘制页面(GuiGraphics g,int mx,int my,float partial) {
        double 时=(Util.getMillis()-起时)*.001;
        var 状态=new 强化状态(方案,基础技能.身体强化.获取投入档位(minecraft.player));
        显影.转至(状态,时*20);
        天幕.显示(g,0,0,宽,高,1,1);
        显示分配(g,minecraft.player,横,纵,身高,全身(mx,my)?17:12,显影,时*20,魔力底色.读取(minecraft.player));
        g.pose().pushPose();
        g.pose().translate(0,0,221);
        for(var 星:星环) {
            boolean 热=!全身(mx,my) && 星.命中(mx,my),选=方案.包含(星.区);
            int 色=热?白:选?金:暗;
            居中(g,星.区.名称(),星.x,星.y,52,色);
            int 侧=Integer.signum(星.x-横);
            int 文心=星.x+侧*9;
            风味引文.绘制(g,font,星.区.指点(),文心,星.y+13,136,热 || 选);
            int sx=星.x-侧*22;
            double 波=.5+.5*sin(时*3.5);
            菱形(g,sx,星.y,选?3:2,选?0xff92edff:0xff86749d);
            if(选 || 热) {
                菱形(g,sx,星.y,1,0xfffcf6d6);
                for(int j=0;j<4;j++) {
                    double 角=j*PI/2;
                    弧(g,sx,星.y,6,6,角+.3,角+1.27,(int)(145+80*波)<<24|金);
                }
            }
        }
        g.pose().popPose();
        居中(g,Component.translatable("enhance.title"),横,41,145,金);
        名称.setHint(方案.名称());
        名称.render(g,mx,my,partial);
        if(!确认) {
            if(可存()) {
                var 指点=全身(mx,my) || 方案.equals(强化分配.全身) ? 强化分配.全身.指点() : Component.translatable("enhance.combine");
                风味引文.绘制(g,font,指点,横,高-34,198,true);
            } else 居中(g,文("invalid"),横,高-27,202,红);
        }
        g.pose().pushPose();
        g.pose().translate(0,0,245);
        if(确认) {
            g.fill(4,4,宽-4,高-4,0xbb090719);
            界面外观.详情(g,横-106,纵-38,212,78);
            居中(g,文("remove",强化方案.读取(minecraft.player).名册().getOrDefault(编号,"")),横,纵-13,188,白);
        }
        绘制按键(g,mx,my);
        g.pose().popPose();
    }
}
