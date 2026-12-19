package com.v2t.puellamagi.client.transformation.preview;

import com.mojang.blaze3d.platform.Lighting;
import com.v2t.puellamagi.foundation.geometry.预览视角;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.client.transformation.model.随身光层;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import com.v2t.puellamagi.client.transformation.model.玩家姿态;
import com.v2t.puellamagi.client.transformation.外观目录;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

public final class 模型预览 {
    private 玩家姿态.模式 mode=玩家姿态.模式.idle;
    public 玩家姿态.模式 mode() { return mode; }
    public void select(玩家姿态.模式 mode) { this.mode=mode; }
    private static final 预览视角 初始 = new 预览视角(16,0);
    private 预览视角 视角=初始;
    private float zoom = 1;
    private float pan;
    private final long start=Util.getMillis();

    public void drag(double dx, double dy, int height) {
        // 放大后的纵向拖动先保留原有的查看细节操作。
        视角=视角.拖动(dx,zoom>1?0:dy,height);
        if(zoom>1) pan=Math.clamp(pan+(float)dy/height,0f,zoom-1);
    }

    public void zoom(int steps) {
        float next = Math.clamp(zoom * (float) Math.pow(1.2, steps), 1f, 4f);
        // 首次放大保持头部入镜，拖动后围绕当前高度继续缩放。
        pan = zoom == 1 ? next - 1 : pan * (next - 1) / (zoom - 1);
        zoom = next;
    }

    public void reset() {
        视角=初始;
        zoom = 1;
        pan = 0;
    }

    private static 角色骨架 选取(AbstractClientPlayer 人,ResourceLocation id) {
        return 变身演出.原貌.equals(id)?外观目录.原版(人.getSkin().model()==PlayerSkin.Model.SLIM):外观目录.获取(id);
    }

    static 角色骨架 当前(AbstractClientPlayer 人) {
        var 能力=人.getData(模组附件.变身能力);
        var 模型=能力.是否已变身()?选取(人,能力.获取模型()):null;
        return 模型!=null?模型:选取(人,变身演出.原貌);
    }

    /** 以身体中心为旋转中心。屏幕预览、世界光幕和命中网格使用同一模型空间。 */
    static void 居中(PoseStack 栈,角色骨架 模型,float 高) {
        float 比=高/模型.stageHeight;
        栈.translate(0,高*.5,0);
        栈.scale(比,-比,-比);
    }

    public boolean render(GuiGraphics g,ResourceLocation id,int x,int y,int width,int height) {
        var player=Minecraft.getInstance().player;
        if (player==null || width<=0 || height<=0) return false;
        var model=选取(player,id);
        if(model==null) return false;
        float extent=Math.min(height*.88f,width*1.24f);
        var pose=new 玩家姿态(model.gait,(Util.getMillis()-start)/50f,mode);
        com.v2t.puellamagi.foundation.client.render.渲染工具.局部裁剪(g,x,y,x+width,y+height);
        try {
            绘制(g,player,model,pose,视角,x+width*.5f,y+height*.5f+extent*(pan-(zoom-1)*.5f),extent*zoom,1,null);
            return true;
        } finally {g.disableScissor();}
    }

    public static void 人偶(GuiGraphics g,AbstractClientPlayer 人,预览视角 角,float x,float y,float 高,float 纵比) {
        人偶(g,人,角,x,y,高,纵比,null);
    }

    public static void 人偶(GuiGraphics g,AbstractClientPlayer 人,预览视角 角,float x,float y,float 高,float 纵比,随身光层 光层) {
        var 模型=当前(人);
        绘制(g,人,模型,new 玩家姿态(模型.gait,0,玩家姿态.模式.idle),角,x,y,高,纵比,光层);
    }

    private static void 绘制(GuiGraphics g,AbstractClientPlayer 人,角色骨架 模型,玩家姿态 动作,
                           预览视角 角,float x,float y,float 高,float 纵比,随身光层 光层) {
        g.flush();
        var 栈=g.pose();
        栈.pushPose();
        try {
            栈.translate(x,y,140);
            栈.scale(1,纵比,Math.min(1,100/高));
            栈.mulPose(角.旋转());
            居中(栈,模型,高);
            Lighting.setupForEntityInInventory();
            模型.drawPose(人,栈,g.bufferSource(),LightTexture.FULL_BRIGHT,动作,Float.POSITIVE_INFINITY,false,false,光层);
            g.flush();
        } finally {
            Lighting.setupFor3DItems();
            栈.popPose();
        }
    }
}
