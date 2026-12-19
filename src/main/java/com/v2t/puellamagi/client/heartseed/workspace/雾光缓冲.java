package com.v2t.puellamagi.client.heartseed.workspace;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import static org.lwjgl.opengl.GL30.*;

/** 各观察者和投影依次借用同一个半分辨率光学厚度场。画幅变化时随当前视口重建。 */
final class 雾光缓冲 implements AutoCloseable {
    private static TextureTarget 场;
    private final int 目标=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
    private final int 来源=glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
    private final int 旧纹理=RenderSystem.getShaderTexture(0);
    private final int[] 视口=new int[4];

    private 雾光缓冲() {glGetIntegerv(GL_VIEWPORT,视口);}

    static 雾光缓冲 开始() {return new 雾光缓冲();}
    static int 纹理() {return 场.getColorTextureId();}
    static void 释放() {
        if(场!=null) 场.destroyBuffers();
        场=null;
    }

    private void 准备() {
        int 宽=Math.max(1,(视口[2]+1)/2),高=Math.max(1,(视口[3]+1)/2);
        if(场==null || 场.width!=宽 || 场.height!=高) {
            释放();
            场=new TextureTarget(宽,高,false,Minecraft.ON_OSX);
            场.setClearColor(0,0,0,0);
            场.setFilterMode(GL_LINEAR);
            // 多层薄雾的贡献远小于 1/255，累积时保留浮点精度。
            GlStateManager._bindTexture(纹理());
            GlStateManager._texImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,宽,高,0,GL_RGBA,GL_FLOAT,null);
            GlStateManager._bindTexture(0);
        }
        场.clear(Minecraft.ON_OSX);
        场.bindWrite(true);
    }

    void 累加(ShaderInstance 程序,MeshData 网) {
        准备();
        RenderSystem.setShaderTexture(0,Minecraft.getInstance().getMainRenderTarget().getDepthTextureId());
        程序.safeGetUniform("FieldSize").set((float)场.width,(float)场.height);
        程序.safeGetUniform("Baseline").set(雾光浓度.基准);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(()->程序);
        BufferUploader.drawWithShader(网);
    }

    @Override public void close() {
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER,目标);
        GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER,来源);
        RenderSystem.viewport(视口[0],视口[1],视口[2],视口[3]);
        RenderSystem.setShaderTexture(0,旧纹理);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
