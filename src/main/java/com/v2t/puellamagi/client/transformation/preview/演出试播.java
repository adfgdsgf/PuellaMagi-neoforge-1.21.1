package com.v2t.puellamagi.client.transformation.preview;

import com.v2t.puellamagi.foundation.client.ui.界面字体;
import com.v2t.puellamagi.client.transformation.外观目录;
import com.v2t.puellamagi.client.transformation.演出画布;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.lwjgl.glfw.GLFW;

/** 只在客户端播放当前草稿。沿用剧目的镜头、音轨和角色渲染，不触发契约或服务器时间轴。 */
public final class 演出试播 extends Screen {
    @Override protected void init() {
        super.init();
        font=界面字体.获取();
    }

    private final Screen parent;
    private final 变身演出 style;
    private long start;
    private SoundInstance sound;

    public 演出试播(Screen parent,变身演出 style) {
        super(外观目录.动画名称(style));
        this.parent=parent;
        this.style=style;
    }

    private void stop() {
        if(sound!=null) minecraft.getSoundManager().stop(sound);
        sound=null;
    }

    @Override public void removed() { stop(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(key==GLFW.GLFW_KEY_SPACE) { stop(); return true; }
        return super.keyPressed(key,scan,mods);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        var actor=外观目录.获取(style.model());
        var scene=外观目录.场景(style.model());
        if (minecraft.player==null || actor==null || scene==null) { onClose(); return; }
        if (sound==null) {
            sound=scene.audio(style.motion());
            minecraft.getSoundManager().play(sound);
            start=Util.getMillis();
        }
        float progress=Math.clamp((Util.getMillis()-start)/(50f*style.motion().ticks),0f,1f);
        float t=scene.time(progress);
        int margin=Math.min(23,height/9);
        int h=Math.min(height-2*margin,width*9/16),w=h*16/9;
        int x=(width-w)/2,y=(height-h)/2;
        g.fill(0,0,width,height,0xff080914);
        演出画布.draw(g,minecraft.player,actor,scene,style.motion(),t,partial,x,y,w,h,true);
        g.fill(x,y+h,x+Math.round(w*progress),y+h+1,0xffa7dcff);
        g.drawCenteredString(font,title,width/2,(y-font.lineHeight)/2,0xffe5ecff);
        g.drawCenteredString(font,外观目录.label("audition_hint"),width/2,height-(y+font.lineHeight)/2,0xffbdc9e7);
    }
}
