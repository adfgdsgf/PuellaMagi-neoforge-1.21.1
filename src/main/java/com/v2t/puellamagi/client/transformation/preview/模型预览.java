package com.v2t.puellamagi.client.transformation.preview;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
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
    private static final float DEFAULT_YAW = -16;
    private float yaw = DEFAULT_YAW;
    private float zoom = 1;
    private float pan;
    private final long start=Util.getMillis();

    public void drag(double dx, double dy, int height) {
        yaw = (yaw - (float) dx * 1.6f) % 360;
        pan = Math.clamp(pan + (float) dy / height, 0f, zoom - 1);
    }

    public void zoom(int steps) {
        float next = Math.clamp(zoom * (float) Math.pow(1.2, steps), 1f, 4f);
        // 首次放大保持头部入镜，拖动后围绕当前高度继续缩放。
        pan = zoom == 1 ? next - 1 : pan * (next - 1) / (zoom - 1);
        zoom = next;
    }

    public void reset() {
        yaw = DEFAULT_YAW;
        zoom = 1;
        pan = 0;
    }

    public boolean render(GuiGraphics g,ResourceLocation id,int x,int y,int width,int height) {
        var player=Minecraft.getInstance().player;
        if (player == null) return false;
        var model=id.equals(变身演出.原貌) ? 外观目录.原版(player.getSkin().model()==PlayerSkin.Model.SLIM) : 外观目录.获取(id);
        if (model==null || width<=0 || height<=0) return false;
        var pose=new 玩家姿态(model.gait,(Util.getMillis()-start)/50f,mode);
        var stack=g.pose();
        float unit=Math.min(height*.88f,width*1.24f)/model.stageHeight;
        g.flush();
        com.v2t.puellamagi.foundation.client.render.渲染工具.局部裁剪(g,x,y,x+width,y+height);
        stack.pushPose();
        try {
            float extent = unit * model.stageHeight;
            stack.translate(x + width * .5f, y + (height + extent) * .5f + extent * pan, 140);
            stack.scale(unit * zoom, -unit * zoom, -unit);
            stack.mulPose(Axis.YP.rotationDegrees(yaw));
            Lighting.setupForEntityInInventory();
            model.drawPose(player,stack,g.bufferSource(),LightTexture.FULL_BRIGHT,pose,Float.POSITIVE_INFINITY,false,false);
            g.flush();
        } finally {
            Lighting.setupFor3DItems();
            stack.popPose();
            g.disableScissor();
        }
        return true;
    }
}
