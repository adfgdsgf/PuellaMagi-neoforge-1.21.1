package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.client.ui.GUI输入框;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.system.development.玩家方案库;
import com.v2t.puellamagi.system.skill.技能条目;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import java.util.Optional;

/** 作品的命名、提交、返回和删除确认共用同一条路径，子页只操作自己的草稿。 */
abstract class 作品星盘<T> extends 星盘页面 {
    private final Screen 上页;
    private final 玩家方案库<T> 库;
    private final boolean 新建;
    private final String 初名;
    protected final ResourceLocation 编号;
    protected T 方案;
    private GUI输入框 名称;
    private boolean 确认;
    private static Component 文(String 键,Object... 值) {return Component.translatable("mana_design."+键,值);}

    作品星盘(Component 标题,Screen 上页,ResourceLocation 编号,ResourceLocation 基础,玩家方案库<T> 库,String 初名) {
        super(标题);
        this.上页=上页;
        this.编号=编号;
        this.库=库;
        this.初名=初名;
        新建=编号.equals(基础);
    }

    @Override protected void init() {
        super.init();
        if(方案==null) 方案=库.查询(minecraft.player,编号);
        var 文本=名称==null?库.读取(minecraft.player).名册().getOrDefault(编号,初名):名称.getValue();
        名称=addRenderableWidget(new GUI输入框(font,横-64,12,128,18,文("name")));
        名称.setMaxLength(技能条目.名称长度);
        名称.setValue(文本);
        名称.启用清空();
        名称.状态(this::可存,()->false);
        布局();
    }

    abstract Component 默认名();
    abstract void 发送(String 名称,Optional<T> 参数);
    abstract boolean 编辑(double x,double y,int 键);
    abstract void 绘制内容(GuiGraphics g,int mx,int my,float partial);
    abstract void 绘制提示(GuiGraphics g,int mx,int my);
    boolean 有效() {return true;}
    void 添加工具() {}
    final boolean 确认中() {return 确认;}

    private String 取名() {return 名称.getValue().isBlank()?默认名().getString():名称.getValue().strip();}
    private boolean 可存() {return 有效() && 库.读取(minecraft.player).可命名(编号,取名());}
    private void 提交(boolean 删除) {
        发送(删除?"":取名(),删除?Optional.empty():Optional.of(方案));
        minecraft.setScreen(上页);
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
        添加工具();
        调色入口();
        按键组.add(new 按键(宽-132,高-37,48,通用("cancel"),()->false,()->true,false,this::onClose));
        按键组.add(new 按键(宽-80,高-37,48,通用("save"),()->false,this::可存,false,()->提交(false)));
    }
    @Override public void onClose() {
        if(确认) {确认=false;布局();}
        else minecraft.setScreen(上页);
    }
    @Override protected final boolean 点击页面(double x,double y,int 键) {
        if(键==0 && 点按(x,y)) return true;
        return 确认 || 编辑(x,y,键) || super.点击页面(x,y,键);
    }
    @Override public boolean keyPressed(int 键,int 扫描,int 修饰) {
        if(确认) {
            if(键==GLFW.GLFW_KEY_ESCAPE) onClose();
            return true;
        }
        if((键==GLFW.GLFW_KEY_ENTER || 键==GLFW.GLFW_KEY_KP_ENTER) && 可存()) {提交(false);return true;}
        return super.keyPressed(键,扫描,修饰);
    }
    @Override protected final void 绘制页面(GuiGraphics g,int mx,int my,float partial) {
        天幕.显示(g,0,0,宽,高,1,1);
        绘制内容(g,mx,my,partial);
        名称.setHint(默认名());
        名称.render(g,mx,my,partial);
        if(!确认) {
            if(!有效() || 可存()) 绘制提示(g,mx,my);
            else 居中(g,文("invalid"),横,高-27,194,红);
        }
        g.pose().pushPose();
        g.pose().translate(0,0,245);
        if(确认) {
            g.fill(4,4,宽-4,高-4,0xbb090719);
            界面外观.详情(g,横-106,纵-38,212,78);
            居中(g,文("remove",库.读取(minecraft.player).名册().getOrDefault(编号,"")),横,纵-13,188,白);
        }
        绘制按键(g,mx,my);
        g.pose().popPose();
    }
}
