package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.heartseed.flow.构思草稿;
import com.v2t.puellamagi.client.heartseed.flow.构思草稿.类别;
import com.v2t.puellamagi.client.heartseed.flow.构思草稿.状态;
import com.v2t.puellamagi.client.heartseed.flow.构思草稿.选项;
import com.v2t.puellamagi.core.network.packets.c2s.魔力作品包;
import com.v2t.puellamagi.client.heartseed.workspace.魔力团绘制;
import com.v2t.puellamagi.foundation.client.surface.正交取景;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.空间参照;
import com.v2t.puellamagi.foundation.geometry.预览视角;
import com.v2t.puellamagi.system.heartseed.flow.造型姿态;
import com.v2t.puellamagi.system.heartseed.flow.魔力对象;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.GUI输入框;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.client.ui.界面外观.图块;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.development.技能作品集;
import com.v2t.puellamagi.system.heartseed.flow.魔力作品;
import com.v2t.puellamagi.system.heartseed.flow.魔力构思;
import com.v2t.puellamagi.system.heartseed.flow.魔力作用;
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

/** 两侧星纹共用绘制和命中位置。星盘只展示、编辑草稿，不执行技能。 */
public final class 魔力构思界面 extends 星盘页面 {
    private final Screen 上页;
    private final ResourceLocation 编号;
    private final boolean 新建;
    private final List<星位> 星环=new ArrayList<>();
    private final List<作用星> 性质=new ArrayList<>();
    private GUI输入框 名称;
    private 构思草稿 草稿;
    private boolean 确认;
    private 重置按钮 重置;
    private long 上帧;

    private static Component 文(String 键,Object... 值) {return Component.translatable("mana_design."+键,值);}
    public 魔力构思界面(Screen 上页,ResourceLocation 编号) {
        super(文("create"));
        this.上页=上页;
        this.编号=编号;
        新建=编号.equals(魔力技能.INSTANCE.获取ID());
    }


    @Override protected void init() {
        super.init();
        var 原件=魔力作品.读取(minecraft.player).查找(编号);
        if(草稿==null) 草稿=new 构思草稿(原件.map(技能作品集.作品::参数).orElse(魔力构思.空白));
        var 原名=名称==null?原件.map(技能作品集.作品::名称).orElse(""):名称.getValue();
        名称=addRenderableWidget(new GUI输入框(font,横-64,12,128,18,文("name")));
        名称.setMaxLength(技能条目.名称长度);
        名称.setValue(原名);
        名称.setHint(文("name"));
        名称.启用清空();
        名称.状态(()->名称.getValue().isEmpty()||可命名(),()->false);
        重置=addRenderableWidget(重置按钮.全部(32,高-37,()->草稿=new 构思草稿(魔力构思.空白)));
        性质.clear();
        var 各项=魔力作用.种类.values();
        for(int i=0;i<各项.length;i++) {
            double 角=Math.toRadians(164.0*(i/(double)(各项.length-1)-.5));
            性质.add(new 作用星(各项[i],横+(int)Math.round(65*Math.sin(角)),纵+7-(int)Math.round(64*Math.cos(角))));
        }
        星环.clear();
        for(var 栏:类别.values()) {
            var 项目=Arrays.stream(选项.values()).filter(v->v.栏==栏).toList();
            for(int i=0;i<项目.size();i++) {
                double 角=Math.toRadians(110.0*(i/(double)(项目.size()-1)-.5));
                int 侧=栏==类别.对象栏?-1:1;
                星环.add(new 星位(项目.get(i),横+侧*(int)Math.round(132*Math.cos(角)),纵+8+(int)Math.round(92*Math.sin(角))));
            }
        }
        布局();
    }

    private boolean 可命名() {return 魔力作品.读取(minecraft.player).可命名(编号,名称.getValue().strip());}
    private boolean 可保存() {return 草稿.作品().有效() && 可命名();}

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
        if(新建) 按键组.add(new 按键(55,高-37,49,文("guided"),
                ()->草稿.作品().equals(魔力构思.引导预设.采用(草稿.作用())),
                ()->草稿.作品().equals(魔力构思.空白.采用(草稿.作用())),false,()->{
            草稿=new 构思草稿(魔力构思.引导预设.采用(草稿.作用()));
            if(名称.getValue().isBlank()) 名称.setValue(文("guided").getString());
        },文("guided.hint")));
        else 按键组.add(new 按键(55,高-37,49,文("delete"),()->false,()->true,true,()->{
            确认=true;
            布局();
        }));
        调色入口();
        按键组.add(new 按键(宽-132,高-37,48,通用("cancel"),()->false,()->true,false,this::onClose));
        按键组.add(new 按键(宽-80,高-37,48,通用("save"),()->false,this::可保存,false,()->提交(Optional.of(草稿.作品()))));
    }

    private boolean 命中中心(double x,double y) {
        return Math.hypot(x-横,y-纵+5)<=34 || GUI按钮.命中检测((int)x,(int)y,横-49,纵+26,98,15);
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

    private static 图块 星纹(int 图标) {
        return new 图块(资源工具.GUI纹理("heart_seed/astral_seals"),672,1792,
                图标%3*224,图标/3*224,224,224,0);
    }

    /** 内环为可叠加的作用，没有名单的排除模式。 */
    private final class 作用星 {
        private final 魔力作用.种类 项;
        private final int x,y,字高;
        private final Component 名;
        private final 图块 纹;
        private float 明度;

        作用星(魔力作用.种类 项,int x,int y) {
            this.项=项;
            this.x=x;
            this.y=y;
            字高=y+(y>纵-15?21:-20);
            名=项.名称();
            纹=星纹(switch(项) {
                case 阻隔->3;
                case 施力->6;
                case 阻滞->16;
                case 约束->11;
                case 感应->18;
            });
            明度=草稿.作用().有(项)?1:0;
        }

        boolean 命中(double a,double b) {
            return Math.hypot(a-x,b-y)<=17 || Math.abs(a-x)<=20 && Math.abs(b-字高)<=7;
        }

        void 画(GuiGraphics g,boolean 热,float 渐变) {
            boolean 亮=草稿.作用().有(项);
            明度+=((亮||热?1:0)-明度)*渐变;
            int 径=12+Math.round(4*明度)+(热?1:0);
            纹.显示(g,x-径,y-径,径*2,径*2,.59f+.41f*明度,.56f+.53f*明度);
            if(亮) 画板图元.菱形(g,x,y+(字高>y?-17:17),2,0xff000000|金);
            居中(g,名,x,字高,40,热?白:亮?金:暗);
        }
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
            纹章=星纹(项.图标);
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

    Screen 返回页() {return 上页;}
    private boolean 有自身() {
        return 草稿.作品().布置().isEmpty() && 草稿.作品().目标().filter(v->v.允许(魔力构思.对象.自身)
                && 魔力构思.对象.非自身.stream().noneMatch(v::允许)).isPresent();
    }

    private boolean 胸前(double x,double y) {
        return 有自身() && Math.hypot(x-(横-16),y-(纵-15))<=10;
    }
    private 魔力构思 上次构思;
    private 球组 缩影;
    private 造型姿态 缩影姿态;
    private Vec3 点向;
    private void 显示缩影(GuiGraphics g,魔力构思 作品,int 径,int 中心,long 时间) {
        if(!作品.equals(上次构思)) {
            点向=new Vec3(0,0,1);
            缩影姿态=作品.布置().map(布置->{
                var 目标=作品.目标().flatMap(v->魔力对象.选取(minecraft.player,v)).orElse(minecraft.player);
                var 系=new 空间参照(Vec3.ZERO,魔力对象.参照(目标).半轴(),0,0);
                点向=布置.朝向(系,作品.造型().半径());
                return 造型姿态.取(作品.造型(),系,布置);
            }).orElse(造型姿态.初始);
            缩影=缩影姿态.展开();
            上次构思=作品;
        }
        var 盒=缩影.范围(Vec3.ZERO);
        var 角=new 预览视角(18,24);
        var 镜头=new 正交取景(角,径*1.65/Math.max(盒.getXsize(),Math.max(盒.getYsize(),盒.getZsize())));
        魔力团绘制.预览(g,镜头,缩影姿态,缩影,盒.getCenter().reverse(),点向,作品.作用(),中心,纵-5,时间/1000.);
    }

    @Override protected void 绘制页面(GuiGraphics g,int mx,int my,float partial) {
        long 现在=Util.getMillis();
        float 渐变=1-(float)Math.exp(-Math.max(0,现在-上帧)/95.);
        上帧=现在;
        天幕.显示(g,0,0,宽,高,1,1);
        int r=27+(int)Math.round(1.5*Math.sin(现在/740.));
        boolean 摆放=!确认 && 命中中心(mx,my);
        var 作品=草稿.作品();
        boolean 内在=!确认 && 胸前(mx,my);
        boolean 自身=有自身();
        if(自身) 强化调配界面.人偶(g,minecraft.player,横-16,纵-5,64,内在?16:12);
        显示缩影(g,作品,自身?15:摆放?r+3:r,自身?横+17:横,现在);
        居中(g,魔力摆放界面.文("title"),横,纵+33,94,摆放?白:金);
        居中(g,文("target"),栏中(类别.对象栏),34,92,金);
        居中(g,文("control"),栏中(类别.控制栏),34,92,蓝);
        星位 悬停=null;
        for(var 星:星环) {
            boolean 热=!确认 && 星.命中(mx,my);
            星.画(g,热,渐变);
            if(热) 悬停=星;
        }
        作用星 作用提示=null;
        for(var 星:性质) {
            boolean 热=!确认 && 星.命中(mx,my);
            星.画(g,热,渐变);
            if(热) 作用提示=星;
        }
        居中(g,作品.对象摘要(),横,43,125,作品.目标().filter(v->!v.有可用项(魔力构思.对象.values())).isPresent()?红:金);
        居中(g,作品.来源摘要(),横,纵+68,156,蓝);
        for(var 控件:renderables) 控件.render(g,mx,my,partial);
        if(确认) {
            g.pose().pushPose();
            g.pose().translate(0,0,230);
            g.fill(4,4,宽-4,高-4,0xbb090719);
            界面外观.详情(g,横-106,纵-38,212,78);
            居中(g,文("remove",魔力作品.读取(minecraft.player).名册().getOrDefault(编号,"")),横,纵-13,188,白);
        }
        绘制按键(g,mx,my);
        if(确认) {
            g.pose().popPose();
            return;
        }
        for(var 键:按键组) {
            if(键.提示()!=null && 键.命中(mx,my) && 键.可用().getAsBoolean()) {
                居中(g,键.提示(),横,高-27,212,金);
                return;
            }
        }
        if(作用提示!=null) 居中(g,文("effect."+作用提示.项.getSerializedName()),横,高-27,204,白);
        else if(作品.作用().各项().isEmpty()) 居中(g,文("effect.empty"),横,高-27,212,红);
        else if(内在) 居中(g,Component.translatable("enhance.hint"),横,高-27,212,金);
        else if(摆放) 居中(g,魔力摆放界面.文("enter",作品.布置摘要()),横,高-27,212,金);
        else if(悬停!=null) 居中(g,文(悬停.项.键+".hint",Component.keybind(com.v2t.puellamagi.常量.技能修饰键标识)),横,高-27,212,白);
        else if(!作品.有效()) 居中(g,文("empty"),横,高-27,212,红);
        else if(!名称.getValue().isBlank() && !可命名()) 居中(g,文("invalid"),横,高-27,212,红);
        else if(名称.getValue().isBlank() && GUI按钮.命中检测(mx,my,宽-80,高-37,48,17))
            居中(g,文("name"),横,高-27,212,金);
    }

    @Override protected boolean 点击页面(double x,double y,int button) {
        if(button==0) {
            if(点按(x,y)) return true;
            if(!确认) for(var 星:性质) if(星.命中(x,y)) {
                setFocused(null);
                草稿.切换(星.项);
                return true;
            }
            if(!确认 && 胸前(x,y)) {
                minecraft.setScreen(new 强化调配界面(this,com.v2t.puellamagi.system.heartseed.基础技能.身体强化.获取ID(),名称.getValue()));
                return true;
            }
            if(!确认 && 命中中心(x,y)) {
                minecraft.setScreen(new 魔力摆放界面(this,草稿));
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
