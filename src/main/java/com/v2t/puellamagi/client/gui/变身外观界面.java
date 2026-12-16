package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.client.gui.component.GUI按钮;
import com.v2t.puellamagi.client.transformation.外观目录;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import static com.v2t.puellamagi.client.transformation.外观目录.label;

public final class 变身外观界面 extends Screen {
    private final Screen parent;
    private 变身演出 draft;
    private boolean failed;

    public 变身外观界面(Screen parent) {
        super(label("title"));
        this.parent=parent;
    }
    @Override protected void init() {
        if (draft==null) draft=外观目录.读取(minecraft.player);
        int x=width/2, y=height/2;
        button(x-120,y-44,240,label("model",外观目录.名称(draft.model())),b->{
            var models=外观目录.模型();
            int index=models.indexOf(draft.model());
            int step=hasShiftDown() ? -1 : 1;
            ResourceLocation next=models.get(Math.floorMod(index+step,models.size()));
            draft=new 变身演出(next,draft.motion());
            rebuildWidgets();
        });
        button(x-120,y-18,240,label("animation",label(draft.motion().name())),b->{
            var options=变身演出.动画.values();
            draft=new 变身演出(draft.model(),options[(draft.motion().ordinal()+1)%options.length]);
            rebuildWidgets();
        });
        button(x-120,y+34,96,label("refresh"),b->{ 外观目录.刷新(); rebuildWidgets(); });
        button(x-20,y+34,68,label("save"),b->{
            failed=!外观目录.保存(minecraft.player,draft);
            if (!failed) onClose();
        });
        button(x+52,y+34,68,Component.translatable("gui.cancel"),b->onClose());
    }

    private void button(int x,int y,int w,Component text,Button.OnPress action) {
        addRenderableWidget(Button.builder(text,action).bounds(x,y,w,20).build(GUI按钮::new));
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        g.drawCenteredString(font,title,width/2,height/2-65,0xffefd5ff);
        var hint=failed ? Component.translatable("gui.puellamagi.settings.failed")
                : draft.model().equals(变身演出.原貌) ? label("original")
                : !外观目录.可用(draft.model()) ? label("missing")
                : 变身演出.跳过(minecraft.player) ? label("skip") : label("duration",draft.motion().ticks/20f);
        g.drawCenteredString(font,hint,width/2,height/2+13,0xffe0cadf);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}
