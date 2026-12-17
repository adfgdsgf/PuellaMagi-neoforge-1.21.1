package com.v2t.puellamagi.client.transformation;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 本人电影背景与选模预览共用同一个舞台，不生成世界实体。 */
public final class 演出画布 {
    private 演出画布() {}

    public static void draw(GuiGraphics g,AbstractClientPlayer player,角色骨架 actor,演出场景 scene,
                            变身演出.动画 motion,float t,float partial,int x,int y,int w,int h,boolean preview) {
        if (w <= 0 || h <= 0) return;
        var v = scene.aim(motion,actor,t);
        g.flush();
        var stack=g.pose();
        g.enableScissor(x,y,x+w,y+h);
        stack.pushPose();
        try {
            stack.translate(x,y,0);
            scene.backdrop.draw(g,w,h,t,v.yaw(),v.pitch());
            g.flush();
            // 界面为正交投影。深度独立缩放，让宝石特写也落在 GUI 的裁剪范围内。
            float k = h / v.height();
            stack.translate(w*.5f,h*.5f,220);
            stack.scale(k,-k,-2);
            stack.mulPose(Axis.ZP.rotationDegrees(v.roll()));
            stack.mulPose(Axis.XP.rotationDegrees(-v.pitch()));
            stack.mulPose(Axis.YP.rotationDegrees(v.yaw()));
            stack.translate(-v.x(),-v.y(),v.z());
            Lighting.setupForEntityInInventory();
            var eye=new Vec3(0,0,4).xRot(-v.pitch()*Mth.DEG_TO_RAD).yRot(v.yaw()*Mth.DEG_TO_RAD)
                    .add(v.x()*角色骨架.UNIT,v.y()*角色骨架.UNIT,v.z()*角色骨架.UNIT);
            scene.render(player,actor,stack,g.bufferSource(),LightTexture.FULL_BRIGHT,partial,t,eye,preview);
            g.flush();
        } finally {
            Lighting.setupFor3DItems();
            stack.popPose();
            g.disableScissor();
        }
    }
}
