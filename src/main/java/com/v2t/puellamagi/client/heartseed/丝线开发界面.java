package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.network.packets.c2s.丝线开发包;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.GUI输入框;
import com.v2t.puellamagi.client.gui.编辑界面;
import com.v2t.puellamagi.foundation.client.ui.数值编辑器;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.weave.丝线开发;
import com.v2t.puellamagi.system.heartseed.weave.丝线技能;
import com.v2t.puellamagi.system.heartseed.weave.丝线参数;
import com.v2t.puellamagi.system.heartseed.weave.丝线参数.项;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static com.v2t.puellamagi.client.heartseed.画板图元.*;

public final class 丝线开发界面 extends 编辑界面 {
    private final Screen 上页;
    private final ResourceLocation id;
    private final boolean 新建;
    private 丝线参数 参数;
    private GUI输入框 名称;
    private int x,y,w,h,分栏,左,右,行距;
    private record 参数行(数值编辑器 编辑器, Button 重置键) {
        boolean 有效() { return 编辑器.输入.内容有效(); }
        void 启用(boolean enabled) { 编辑器.active = 编辑器.输入.active = 重置键.active = enabled; }
    }
    private final EnumMap<项,参数行> 各项 = new EnumMap<>(项.class);
    private boolean 确认;
    private record 按钮(int x,int y,int w,String key,boolean 危险,Runnable 操作) {
        boolean 命中(int mx,int my) { return GUI按钮.命中检测(mx,my,x,y,w,17); }
    }
    private final List<按钮> 按钮组 = new ArrayList<>();

    public 丝线开发界面(Screen parent,ResourceLocation id) {
        super(文本("create"));
        上页 = parent;
        this.id = id;
        新建 = id.equals(丝线技能.INSTANCE.获取ID());
    }

    private static Component 文本(String key,Object... args) {
        return Component.translatable("thread.design."+key,args);
    }

    @Override protected void init() {
        w = Math.min(386,width-8);
        h = Math.min(226,height-8);
        x = (width-w)/2;
        y = (height-h)/2;
        分栏 = x+w/3;
        左 = 分栏+50;
        var resetLabel = Component.translatable("gui.puellamagi.button.reset");
        int resetWidth = Math.max(29,font.width(resetLabel)+8);
        int resetX = x+w-18-resetWidth;
        右 = resetX-13;
        行距 = (h-76)/项.values().length;
        var existing = 丝线开发.读取(minecraft.player).查找(id);
        if (参数 == null) 参数 = existing.map(丝线开发.记录::参数).orElse(丝线参数.默认);
        String name = 名称 == null ? existing.map(丝线开发.记录::名称).orElse("") : 名称.getValue();
        名称 = addRenderableWidget(new GUI输入框(font,分栏+4,y+11,w-w/3-18,18,文本("name")));
        名称.setMaxLength(丝线开发.名称长度);
        名称.setHint(文本("name"));
        名称.setValue(name);
        名称.启用清空();
        名称.状态(() -> 名称.getValue().isEmpty() || 名称可用(),() -> false);
        各项.clear();
        int high = Math.min(17,行距-1);
        for (var key : 项.values()) {
            var range = key.编辑范围();
            var row = addRenderableWidget(new 数值编辑器(font,左,行中(key)-high/2,右-左,high,42,
                    Component.translatable(key.key),range.显示(参数.值(key)),range.最小(),range.最大(),
                    range.默认值(),range.步长(),range::合法,raw -> {
                        if (range.合法(raw)) 参数 = 参数.修改(key,range.编码(raw));
                    }));
            row.输入.状态(() -> range.合法(row.输入.getValue()),() -> 参数.值(key)!=0);
            addRenderableWidget(row.输入);
            var reset = addRenderableWidget(Button.builder(resetLabel,b -> 重置(key))
                    .bounds(resetX,row.getY(),resetWidth,high).build(GUI按钮::new));
            reset.setTooltip(Tooltip.create(Component.translatable("gui.puellamagi.settings.default",
                    range.显示(0)+key.单位())));
            各项.put(key,new 参数行(row,reset));
        }
        布局();
    }

    private void 布局() {
        按钮组.clear();
        名称.active = !确认;
        各项.values().forEach(row -> row.启用(!确认));
        if (确认) {
            int cx = width/2, by = height/2+10;
            按钮组.add(new 按钮(cx-77,by,74,"cancel",false,() -> 确认(false)));
            按钮组.add(new 按钮(cx+3,by,74,"confirm",true,() -> 提交(Optional.empty())));
            return;
        }
        int by = y+h-29;
        int bw = Math.max(48,(分栏-x-22)/2);
        if (!新建) 按钮组.add(new 按钮(x+13,by,bw,"delete",true,() -> 确认(true)));
        按钮组.add(new 按钮(x+18+bw,by,bw,"reset",false,() -> 各项.keySet().forEach(this::重置)));
        按钮组.add(new 按钮(x+w-146,by,62,"cancel",false,this::onClose));
        按钮组.add(new 按钮(x+w-79,by,65,"save",false,() -> 提交(Optional.of(参数))));
    }

    private void 确认(boolean open) {
        确认 = open;
        setFocused(null);
        布局();
    }

    private void 重置(项 key) {
        setFocused(null);
        各项.get(key).编辑器.输入.setValue(key.编辑范围().显示(0));
    }

    private boolean 可保存() {
        return 名称可用() && 各项.values().stream().allMatch(参数行::有效);
    }

    private boolean 名称可用() {
        return 丝线开发.读取(minecraft.player).可命名(id,名称.getValue().strip());
    }

    private void 提交(Optional<丝线参数> data) {
        网络工具.发送到服务端(new 丝线开发包(id,名称.getValue().strip(),data));
        minecraft.setScreen(上页);
    }

    @Override public void onClose() {
        if (确认) 确认(false);
        else minecraft.setScreen(上页);
    }
    @Override public boolean isPauseScreen() { return false; }

    private int 行中(项 key) { return y+37+(h-73-行距*项.values().length)/2+行距*key.ordinal()+行距/2; }
    private 项 命中(double mx,double my) {
        if (确认 || mx<分栏+7 || mx>x+w-16) return null;
        for (var key : 项.values()) if (Math.abs(my-行中(key))<=行距*.5) return key;
        return null;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        g.fill(0,0,width,height,0x99070614);
        界面外观.主面板(g,x,y,w,h);
        界面外观.详情(g,x+10,y+35,分栏-x-12,h-70);
        界面外观.详情(g,分栏+3,y+35,x+w-14-分栏,h-70);
        g.drawCenteredString(font,文本(新建?"create":"edit"),(x+分栏)/2+4,y+16,亮);
        名称.render(g,mx,my,partial);
        int level = 丝线技能.INSTANCE.获取投入档位(minecraft.player);
        var sample = 参数.预览(level);
        丝线试样.绘制(g,x+18,y+44,分栏-10,y+h-111,sample.物性());
        界面外观.分隔线(g,x+18,y+h-108,分栏-x-28);
        g.drawCenteredString(font,文本("segment",level),(x+分栏)/2+4,y+h-99,亮);
        数值(g,"load",sample.物性().截面().极限拉力(),y+h-84,蓝);
        数值(g,"output",sample.出力(),y+h-69,金);
        数值(g,"mana",sample.魔耗(),y+h-54,蓝);
        var hover = 命中(mx,my);
        for (var key : 项.values()) {
            int cy = 行中(key);
            var row = 各项.get(key);
            g.drawString(font,Component.translatable(key.key),分栏+12,cy-4,key==hover ? 亮 : 0xe9dced);
            row.编辑器.render(g,mx,my,partial);
            row.编辑器.输入.render(g,mx,my,partial);
            row.重置键.render(g,mx,my,partial);
            g.drawString(font,key.单位(),右+2,cy-4,参数.值(key)==0 ? 0xb6a9c8 : 蓝);
        }
        if (确认) {
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0,0,240);
            g.fill(0,0,width,height,0xb0070614);
            界面外观.主面板(g,width/2-112,height/2-40,224,80);
            var name = 丝线开发.读取(minecraft.player).查找(id).map(丝线开发.记录::名称).orElse("");
            g.drawCenteredString(font,文本("remove",name),width/2,height/2-20,亮);
        }
        for (var b : 按钮组) {
            boolean enabled = !b.key.equals("save") || 可保存();
            GUI按钮.绘制(g,font,b.x,b.y,b.w,17,文本(b.key),mx,my,b.危险,enabled);
            if (!enabled && b.命中(mx,my)) g.renderTooltip(font,文本(名称可用()?"range":"invalid"),mx,my);
        }
        if (确认) {
            g.flush();
            g.pose().popPose();
        } else if (hover!=null && !isDragging()) {
            if (mx<左) {
                var lines = font.split(Component.translatable(hover.key+".hint"),Math.min(158,width/2-18));
                g.renderTooltip(font,lines,左-8,my);
            } else if (各项.get(hover).编辑器.输入.isHovered() && !各项.get(hover).有效()) {
                var range = hover.编辑范围();
                g.renderTooltip(font,Component.literal(range.最小()+" – "+range.最大()),mx,my);
            }
        }
    }

    private void 数值(GuiGraphics g,String key,double value,int top,int tint) {
        String s = value==Math.rint(value) ? Integer.toString((int)value) : String.format(Locale.ROOT,"%.2f",value);
        g.drawString(font,文本(key),x+20,top,0xd8c7df);
        g.drawString(font,s,分栏-11-font.width(s),top,tint);
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (button==0) for (var b : 按钮组) {
            if (b.命中((int)mx,(int)my)) {
                if (!b.key.equals("save") || 可保存()) b.操作.run();
                return true;
            }
        }
        if (确认) return true;
        var key = 命中(mx,my);
        if (key!=null && button==1) {
            重置(key);
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }

    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        var key = 命中(mx,my);
        return key!=null && mx<各项.get(key).重置键.getX()
                && 各项.get(key).编辑器.mouseScrolled(mx,my,dx,dy);
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        return 结束编辑(key,scan,mods) || super.keyPressed(key,scan,mods);
    }
}
