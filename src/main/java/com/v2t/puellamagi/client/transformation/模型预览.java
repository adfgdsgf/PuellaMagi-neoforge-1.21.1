package com.v2t.puellamagi.client.transformation;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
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
    private float yaw=-16;
    private final long start=Util.getMillis();

    public void rotate(double dx) { yaw=(yaw-(float)dx*1.6f)%360; }

    public boolean render(GuiGraphics g,ResourceLocation id,int x,int y,int width,int height) {
        var player=Minecraft.getInstance().player;
        var model=id.equals(变身演出.原貌) ? 外观目录.原版(player.getSkin().model()==PlayerSkin.Model.SLIM) : 外观目录.获取(id);
        if (model==null) return false;
        var pose=new 玩家姿态(model.gait,(Util.getMillis()-start)/50f,mode);
        var stack=g.pose();
        float unit=Math.min(height*.88f,width*1.24f)/角色骨架.STAGE;
        g.flush();
        g.enableScissor(x,y,x+width,y+height);
        stack.pushPose();
        try {
            stack.translate(x+width*.5f,y+(height+unit*角色骨架.STAGE)*.5f,140);
            stack.scale(unit,-unit,-unit);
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
