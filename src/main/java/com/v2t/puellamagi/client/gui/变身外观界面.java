package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.client.gui.component.*;
import com.v2t.puellamagi.client.transformation.外观目录;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import com.v2t.puellamagi.client.transformation.模型预览;
import com.v2t.puellamagi.client.transformation.模型缩略图;
import com.v2t.puellamagi.client.transformation.玩家姿态.模式;
import static com.v2t.puellamagi.client.transformation.外观目录.label;

public final class 变身外观界面 extends Screen {
    private final Screen parent;
    private final GUI滚动条 scroll=new GUI滚动条(0,0,1);
    private final List<模型卡> cards=new ArrayList<>();
    private int columns,visibleRows;
    private final 模型缩略图 thumbnail=new 模型缩略图();
    private List<ResourceLocation> results=List.of();
    private GUI输入框 search;
    private 变身演出 draft;
    private boolean failed,unavailable;
    private int x,y,w,top,bottom,panel,previewWidth;
    private boolean rotating;
    private final 模型预览 preview=new 模型预览();

    public 变身外观界面(Screen parent) {
        super(label("title"));
        this.parent=parent;
    }

    @Override protected void init() {
        if (draft==null) draft=外观目录.读取(minecraft.player);
        String query=search==null?"":search.getValue();
        int gridHeight=Math.clamp(height-144,72,288);
        int full=Math.min(width-32,730);
        panel=(width-full)/2;
        previewWidth=Math.min(full/3,230);
        x=panel+previewWidth+9;
        w=full-previewWidth-9;
        y=(height-gridHeight-122)/2;
        top=y+46;
        bottom=top+gridHeight;
        boolean ysm=YSM选模.可用();
        int reserved=ysm?Math.min(94,w/2):0;
        var modes=new EnumMap<模式,Button>(模式.class);
        int cell=previewWidth/模式.values().length;
        for (var mode:模式.values()) {
            var b=button(panel+cell*mode.ordinal(),bottom+4,cell-1,label(mode.name()),btn->{
                preview.select(mode);
                modes.forEach((key,button)->button.active=key!=preview.mode());
            });
            modes.put(mode,b);
            b.active=mode!=preview.mode();
        }
        search=addRenderableWidget(new GUI输入框(font,x,y+21,w-reserved,19,label("search")));
        search.setHint(label("search"));
        search.启用清空();
        search.setMaxLength(100);
        search.setValue(query);
        search.setResponder(s->filter(false));
        if (ysm) button(x+w-reserved+4,y+21,reserved-4,label("native"),b->{
            if (YSM选模.打开(this)) {
                draft=new 变身演出(变身演出.原貌,draft.motion());
                search.setValue("");
            } else unavailable=true;
        }).setTooltip(Tooltip.create(label("native_tip")));
        thumbnail.close();
        cards.clear();
        int gridWidth=w-9;
        columns=Math.max(1,gridWidth/56);
        visibleRows=Math.max(1,gridHeight/72);
        for(int i=0;i<columns*visibleRows;i++) {
            int col=i%columns,row=i/columns;
            int left=x+col*gridWidth/columns,upper=top+row*gridHeight/visibleRows;
            int right=x+(col+1)*gridWidth/columns,lower=top+(row+1)*gridHeight/visibleRows;
            cards.add(addRenderableWidget(new 模型卡(left,upper,right-left-3,lower-upper-3)));
        }
        scroll.位置(x+w-6,top).尺寸(6,gridHeight).滚动回调(this::update);
        filter(true);
        button(x,bottom+4,w,label("animation",label(draft.motion().name())),b->{
            var options=变身演出.动画.values();
            draft=new 变身演出(draft.model(),options[(draft.motion().ordinal()+1)%options.length]);
            b.setMessage(label("animation",label(draft.motion().name())));
        });
        button(panel,bottom+49,full-146,label("refresh"),b->{ thumbnail.close(); 外观目录.刷新(); filter(true); });
        button(x+w-142,bottom+49,69,label("save"),b->{
            failed=!外观目录.保存(minecraft.player,draft);
            if (!failed) onClose();
        });
        button(x+w-69,bottom+49,69,Component.translatable("gui.cancel"),b->onClose());
    }

    private Component name(ResourceLocation id) {
        return id.equals(变身演出.原貌) && YSM选模.可用()?label("follow"):外观目录.名称(id);
    }

    private void filter(boolean reveal) {
        String key=search.getValue().strip().toLowerCase(Locale.ROOT);
        results=外观目录.模型().stream().filter(id->name(id).getString().toLowerCase(Locale.ROOT).contains(key)).toList();
        scroll.滚动范围(Math.ceilDiv(results.size(),columns),visibleRows);
        scroll.设置当前行(reveal?Math.max(0,results.indexOf(draft.model())/columns-visibleRows/2):0);
        update();
    }

    private void update() {
        int first=Math.min(results.size(),scroll.获取当前行()*columns);
        thumbnail.retain(new HashSet<>(results.subList(first,Math.min(results.size(),first+cards.size()))));
        for(int i=0;i<cards.size();i++) {
            var card=cards.get(i);
            card.visible=first+i<results.size();
            if (card.visible) card.bind(results.get(first+i));
        }
    }

    private final class 模型卡 extends Button {
        private ResourceLocation id;
        private String caption;
        模型卡(int x,int y,int w,int h) {
            super(Button.builder(Component.empty(),b->{}).bounds(x,y,w,h));
        }
        void bind(ResourceLocation value) {
            id=value;
            var title=name(id);
            setMessage(title);

            String text=外观目录.简称(id).getString();
            caption=font.width(text)<=width-4 ? text : font.plainSubstrByWidth(text,width-4-font.width("…"))+"…";
        }
        @Override public void onPress() {
            draft=new 变身演出(id,draft.motion());
            failed=unavailable=false;
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int left=getX(),upper=getY(),center=left+width/2;
            boolean selected=draft.model().equals(id),hover=isHoveredOrFocused();
            int accent=selected?0xffffda88:hover?0xffdcc1ff:0xff5c456d;
            g.fillGradient(left,upper,left+width,upper+height,selected?0xff574064:hover?0xff503962:0xff30213f,0xff140f20);
            g.renderOutline(left,upper,width,height,accent);
            boolean nativeModel=id.equals(变身演出.原貌) && YSM选模.可用();
            String placeholder=nativeModel ? "YSM" : switch(thumbnail.render(g,id,left+2,upper+2,width-4,height-15)) {
                case 就绪 -> "";
                case 等待 -> "…";
                case 失败 -> "?";
            };
            if (!placeholder.isEmpty()) g.drawCenteredString(font,placeholder,center,upper+height/2-8,accent);
            g.drawCenteredString(font,caption,center,upper+height-11,selected?accent:0xffefe5fc);
            if (selected) g.drawString(font,"✓",left+4,upper+4,accent);
        }
    }

    private Button button(int left,int t,int width,Component text,Button.OnPress action) {
        return addRenderableWidget(Button.builder(text,action).bounds(left,t,width,20).build(GUI按钮::new));
    }

    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        return scroll.mouseScrolled(mx,my,dx,dy,scroll.坐标在滚动区域内(mx,my,x,top,w,bottom-top))
                ||super.mouseScrolled(mx,my,dx,dy);
    }
    @Override public boolean mouseClicked(double mx,double my,int b) {
        if (b==0 && mx>=panel && mx<panel+previewWidth && my>=y+20 && my<bottom) return rotating=true;
        return scroll.mouseClicked(mx,my,b)||super.mouseClicked(mx,my,b);
    }
    @Override public boolean mouseDragged(double mx,double my,int b,double dx,double dy) {
        if (rotating && b==0) { preview.rotate(dx); return true; }
        return scroll.mouseDragged(mx,my,b,dx,dy)||super.mouseDragged(mx,my,b,dx,dy);
    }
    @Override public boolean mouseReleased(double mx,double my,int b) {
        if (b==0) rotating=false;
        return scroll.mouseReleased(mx,my,b)||super.mouseReleased(mx,my,b);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (key==GLFW.GLFW_KEY_PAGE_UP || key==GLFW.GLFW_KEY_PAGE_DOWN) {
            scroll.设置当前行(scroll.获取当前行()+(key==GLFW.GLFW_KEY_PAGE_UP?-visibleRows:visibleRows));
            return true;
        }
        if (key==GLFW.GLFW_KEY_F && hasControlDown()) { setFocused(search); return true; }
        return super.keyPressed(key,scan,mods);
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial) {
        super.renderBackground(g,mx,my,partial);
        界面外观.主面板(g,panel-11,y-9,x+w-panel+22,bottom-y+88);
        界面外观.详情(g,panel,y+20,previewWidth,bottom-y-20);
        g.drawCenteredString(font,font.plainSubstrByWidth(name(draft.model()).getString(),previewWidth-4),
                panel+previewWidth/2,y+5,0xfff5dbac);
        boolean nativeModel=draft.model().equals(变身演出.原貌) && YSM选模.可用();
        boolean visible=!nativeModel && preview.render(g,draft.model(),panel,y+21,previewWidth,bottom-y-35);
        g.drawCenteredString(font,label(nativeModel?"native_preview":visible?"rotate":"no_preview"),panel+previewWidth/2,visible?bottom-12:(y+bottom)/2,0xffcdb7d7);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        thumbnail.beginFrame();
        super.render(g,mx,my,partial);

        String count=results.size()+" / "+外观目录.模型().size();
        var hovered=cards.stream().filter(card->card.visible && card.isHovered()).findFirst();
        Component heading=hovered.map(Button::getMessage).orElse(title);
        int space=w-font.width(count)-8;
        g.drawString(font,font.plainSubstrByWidth(heading.getString(),space),x,y+5,0xffefd5ff);
        if (font.width(heading)>space) setTooltipForNextRenderPass(heading);
        g.drawString(font,count,x+w-font.width(count),y+5,0xffd6c2dd);
        scroll.绘制(g,mx,my);
        if (results.isEmpty()) g.drawCenteredString(font,label("empty"),x+w/2,(top+bottom)/2,0xffe0cadf);
        var hint=failed ? Component.translatable("gui.puellamagi.settings.failed")
                : unavailable ? label("error")
                : draft.model().equals(变身演出.原貌) ? name(draft.model())
                : !外观目录.可用(draft.model()) ? label("missing")
                : 变身演出.跳过(minecraft.player) ? label("skip") : label("duration",draft.motion().ticks/20f);
        g.drawCenteredString(font,hint,width/2,bottom+32,0xffe0cadf);
    }
    @Override public void removed() { thumbnail.close(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
