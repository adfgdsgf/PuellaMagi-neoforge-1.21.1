package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.heartseed.flow.构思草稿;
import com.v2t.puellamagi.client.heartseed.flow.构思草稿.类别;
import com.v2t.puellamagi.client.heartseed.flow.构思草稿.状态;
import com.v2t.puellamagi.client.heartseed.flow.构思草稿.选项;
import com.v2t.puellamagi.core.network.packets.c2s.魔力作品包;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.GUI输入框;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.client.ui.界面外观.图块;
import com.v2t.puellamagi.foundation.client.ui.自适应界面;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.development.技能作品集;
import com.v2t.puellamagi.system.heartseed.flow.魔力作品;
import com.v2t.puellamagi.system.heartseed.flow.魔力构思;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.skill.技能条目;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/** 两侧星纹共用绘制和命中位置。星盘只展示、编辑草稿，不执行技能。 */
public final class 魔力构思界面 extends 自适应界面 {
    private static final int 宽=480,高=288,横=宽/2,纵=高/2;
    private static final int 金=0xffe2aa,蓝=0xa5eeff,白=0xf7f0ff,暗=0xafa8c8,红=0xff928e;
    private static final 图块 天幕=new 图块(资源工具.GUI纹理("heart_seed/astral_sky"),2240,1344,0,0,2240,1344,0);
    private static final 图块 心种=new 图块(资源工具.GUI纹理("heart_seed/heart_seed"),1254,1254,0,0,1254,1254,0);
    private final Screen 上页;
    private final ResourceLocation 编号;
    private final boolean 新建;
    private final List<星位> 星环=new ArrayList<>();
    private final List<按键> 按键组=new ArrayList<>();
    private GUI输入框 名称;
    private 构思草稿 草稿;
    private boolean 确认;
    private 重置按钮 重置;
    private long 上帧;

    private static Component 文(String 键,Object... 值) {return Component.translatable("mana_design."+键,值);}
    private static Component 通用(String 键) {return Component.translatable("gui.puellamagi.button."+键);}

    public 魔力构思界面(Screen 上页,ResourceLocation 编号) {
        super(文("create"),宽,高);
        this.上页=上页;
        this.编号=编号;
        新建=编号.equals(魔力技能.INSTANCE.获取ID());
    }

    @Override protected float 画幅占比() {return .92f;}
    @Override public boolean isPauseScreen() {return false;}

    @Override protected void init() {
        super.init();
        var 原件=魔力作品.读取(minecraft.player).查找(编号);
        if(草稿==null) 草稿=new 构思草稿(原件.map(技能作品集.作品::参数).orElse(魔力构思.默认));
        var 原名=名称==null?原件.map(技能作品集.作品::名称).orElse(""):名称.getValue();
        名称=addRenderableWidget(new GUI输入框(font,横-64,12,128,18,文("name")));
        名称.setMaxLength(技能条目.名称长度);
        名称.setValue(原名);
        名称.setHint(文("name"));
        名称.启用清空();
        名称.状态(()->名称.getValue().isEmpty()||可命名(),()->false);
        重置=addRenderableWidget(重置按钮.全部(32,高-37,()->草稿=new 构思草稿(魔力构思.默认)));
        星环.clear();
        for(var 栏:类别.values()) {
            var 项目=Arrays.stream(选项.values()).filter(v->v.栏==栏).toList();
            for(int i=0;i<项目.size();i++) {
                double 角=Math.toRadians(120.0*(i/(double)(项目.size()-1)-.5));
                int 侧=栏==类别.对象栏?-1:1;
                星环.add(new 星位(项目.get(i),横+侧*(int)Math.round(99*Math.cos(角)),纵+(int)Math.round(99*Math.sin(角))));
            }
        }
        布局();
    }

    private boolean 可命名() {return 魔力作品.读取(minecraft.player).可命名(编号,名称.getValue().strip());}
    private boolean 可保存() {return 草稿.作品().有效() && 可命名();}

    private record 按键(int x,int y,int 宽,Component 标签,BooleanSupplier 选中,BooleanSupplier 可用,boolean 危险,Runnable 点击) {
        boolean 命中(int a,int b) {return GUI按钮.命中检测(a,b,x,y,宽,17);}
    }

    private void 布局() {
        按键组.clear();
        名称.active=重置.visible=重置.active=!确认;
        if(确认) {
            按键组.add(new 按键(横-72,纵+9,68,通用("cancel"),()->false,()->true,false,this::onClose));
            按键组.add(new 按键(横+4,纵+9,68,文("confirm"),()->false,()->true,true,()->提交(Optional.empty())));
            return;
        }
        for(var 栏:类别.values()) {
            int 中=栏中(栏);
            for(boolean 排除:new boolean[]{false,true}) {
                按键组.add(new 按键(中+(排除?2:-45),49,43,文(排除?"deny":"allow"),
                        ()->草稿.排除(栏)==排除,()->true,false,()->草稿.模式(栏,排除)));
            }
        }
        if(!新建) 按键组.add(new 按键(55,高-37,49,文("delete"),()->false,()->true,true,()->{
            确认=true;
            布局();
        }));
        按键组.add(new 按键(宽-132,高-37,48,通用("cancel"),()->false,()->true,false,this::onClose));
        按键组.add(new 按键(宽-80,高-37,48,通用("save"),()->false,this::可保存,false,()->提交(Optional.of(草稿.作品()))));
    }

    private int 栏中(类别 栏) {return 栏==类别.对象栏?75:宽-75;}
    private void 提交(Optional<魔力构思> 方案) {
        网络工具.发送到服务端(new 魔力作品包(编号,名称.getValue().strip(),方案));
        minecraft.setScreen(上页);
    }
    @Override public void onClose() {
        if(确认) {确认=false;布局();}
        else minecraft.setScreen(上页);
    }

    private final class 星位 {
        private final 选项 项;
        private final int x,y;
        private final Component 标签;
        private final 图块 纹章;
        private float 明度;

        星位(选项 项,int x,int y) {
            this.项=项;
            this.x=x;
            this.y=y;
            标签=文(项.键);
            纹章=new 图块(资源工具.GUI纹理("heart_seed/astral_seals"),672,1792,
                    项.图标%3*224,项.图标/3*224,224,224,0);
            明度=草稿.标记(项)==状态.未选?0:1;
        }

        private int 字左() {
            int 间距=y==纵?35:25;
            return 项.栏==类别.对象栏?x-间距-font.width(标签):x+间距;
        }
        boolean 命中(int a,int b) {
            return (x-a)*(x-a)+(y-b)*(y-b)<=18*18
                    || GUI按钮.命中检测(a,b,字左()-4,y-8,font.width(标签)+8,16);
        }

        void 画(GuiGraphics g,boolean 热,float 渐变) {
            var 记=草稿.标记(项);
            boolean 亮=记!=状态.未选;
            明度+=((亮||热?1:0)-明度)*渐变;
            int 径=13+Math.round(4*明度)+(热?2:0);
            纹章.显示(g,x-径,y-径,径*2,径*2,.64f+.36f*明度,.62f+.42f*明度);
            int 色=switch(记) {
                case 已选 -> 项.栏==类别.对象栏?金:蓝;
                case 排除 -> 红;
                case 部分 -> 0xd7befd;
                case 未选 -> 暗;
            };
            if(亮) {
                int 边=x+(项.栏==类别.对象栏?20:-20);
                if(记==状态.排除) g.drawCenteredString(font,"×",边,y-4,红);
                else 画板图元.菱形(g,边,y,记==状态.已选?2:1,0xff000000|色);
            }
            g.drawString(font,标签,字左(),y-4,热?白:色);
        }
    }

    private void 居中(GuiGraphics g,Component 文字,int x,int y,int 限宽,int 颜色) {
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,y,0);
        float 比例=Math.min(1f,(float)限宽/Math.max(1,font.width(文字)));
        pose.scale(比例,比例,1);
        g.drawCenteredString(font,文字,0,-4,颜色);
        pose.popPose();
    }

    @Override protected void 绘制页面(GuiGraphics g,int mx,int my,float partial) {
        long 现在=Util.getMillis();
        float 渐变=1-(float)Math.exp(-Math.max(0,现在-上帧)/95.);
        上帧=现在;
        天幕.显示(g,0,0,宽,高,1,1);
        int r=33+(int)Math.round(1.5*Math.sin(现在/740.));
        心种.显示(g,横-r,纵-r-5,2*r,2*r,1,1);
        居中(g,文("target"),栏中(类别.对象栏),34,92,金);
        居中(g,文("control"),栏中(类别.控制栏),34,92,蓝);
        星位 悬停=null;
        for(var 星:星环) {
            boolean 热=!确认 && 星.命中(mx,my);
            星.画(g,热,渐变);
            if(热) 悬停=星;
        }
        var 作品=草稿.作品();
        居中(g,作品.对象摘要(),横,纵-54,123,作品.有效()?金:红);
        居中(g,作品.来源摘要(),横,纵+48,125,蓝);
        for(var 控件:renderables) 控件.render(g,mx,my,partial);
        if(确认) {
            g.pose().pushPose();
            g.pose().translate(0,0,230);
            g.fill(4,4,宽-4,高-4,0xbb090719);
            界面外观.详情(g,横-106,纵-38,212,78);
            居中(g,文("remove",魔力作品.读取(minecraft.player).名册().getOrDefault(编号,"")),横,纵-13,188,白);
        }
        for(var b:按键组) {
            boolean 可用=b.可用.getAsBoolean();
            界面外观.按钮(g,b.x,b.y,b.宽,17,b.命中(mx,my)&&可用,b.选中.getAsBoolean(),可用?1:.45f);
            GUI按钮.绘制标签(g,font,b.标签,b.x,b.y,b.宽,17,!可用?暗:b.危险?红:b.选中.getAsBoolean()?金:白);
        }
        if(确认) {
            g.pose().popPose();
            return;
        }
        if(悬停!=null) 居中(g,文(悬停.项.键+".hint"),横,高-27,212,白);
        else if(!作品.有效()) 居中(g,文("empty"),横,高-27,212,红);
        else if(!名称.getValue().isBlank() && !可命名()) 居中(g,文("invalid"),横,高-27,212,红);
        else if(名称.getValue().isBlank() && GUI按钮.命中检测(mx,my,宽-80,高-37,48,17))
            居中(g,文("name"),横,高-27,212,金);
    }

    @Override protected boolean 点击页面(double x,double y,int button) {
        if(button==0) {
            for(var b:按键组) if(b.命中((int)x,(int)y)) {
                setFocused(null);
                if(b.可用.getAsBoolean()) b.点击.run();
                return true;
            }
            if(!确认) for(var 星:星环) if(星.命中((int)x,(int)y)) {
                setFocused(null);
                草稿.切换(星.项);
                return true;
            }
        }
        return 确认 || super.点击页面(x,y,button);
    }

    @Override public boolean keyPressed(int 键,int 扫描,int 修饰) {
        if(确认) {
            if(键==GLFW.GLFW_KEY_ESCAPE) onClose();
            return true;
        }
        if((键==GLFW.GLFW_KEY_ENTER||键==GLFW.GLFW_KEY_KP_ENTER)&&可保存()) {
            提交(Optional.of(草稿.作品()));
            return true;
        }
        return super.keyPressed(键,扫描,修饰);
    }
}
