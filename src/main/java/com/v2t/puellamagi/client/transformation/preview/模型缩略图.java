package com.v2t.puellamagi.client.transformation.preview;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import com.v2t.puellamagi.client.transformation.外观目录;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/** 一次选模会话只缓存可见格子的静态正面图。滚动重叠的行沿用已有图像。 */
public final class 模型缩略图 implements AutoCloseable {
    private static final long FRAME_BUDGET_NS=5_000_000L;
    private long spent;
    private final Map<ResourceLocation,Optional<TextureTarget>> images=new HashMap<>();
    public enum 状态 { 就绪, 等待, 失败 }
    public void beginFrame() { spent=0; }
    private final 模型预览 camera=new 模型预览();

    public void retain(Set<ResourceLocation> visible) {
        images.entrySet().removeIf(entry->{
            if (visible.contains(entry.getKey())) return false;
            entry.getValue().ifPresent(TextureTarget::destroyBuffers);
            return true;
        });
    }
    @Override public void close() { retain(Set.of()); }

    private TextureTarget capture(GuiGraphics g,ResourceLocation id,int w,int h) {
        var mc=Minecraft.getInstance();
        int scale=(int)mc.getWindow().getGuiScale();
        float 放大 = g.pose().last().pose().m00();
        w = Math.max(1,Math.round(w*放大));
        h = Math.max(1,Math.round(h*放大));
        g.flush();
        var image=new TextureTarget(w*scale,h*scale,true,Minecraft.ON_OSX);
        boolean rendered=false;
        try {
            image.setClearColor(0,0,0,0);
            image.clear(Minecraft.ON_OSX);
            image.bindWrite(false);
            // 沿用 GUI 投影，将格子放在视口左下角，由离屏缓冲区裁剪。
            RenderSystem.viewport(0,0,g.guiWidth()*scale,g.guiHeight()*scale);
            int 宽=w,高=h;
            g.pose().pushPose();
            try {
                g.pose().setIdentity();
                rendered=外观目录.临时预览(id,()->camera.render(g,id,0,g.guiHeight()-高,宽,高));
            } finally { g.pose().popPose(); }
            return rendered?image:null;
        } finally {
            if (!rendered) image.destroyBuffers();
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    public 状态 render(GuiGraphics g,ResourceLocation id,int x,int y,int w,int h) {
        var cached=images.get(id);
        if (cached==null) {
            if (spent>=FRAME_BUDGET_NS) return 状态.等待;
            long start=System.nanoTime();
            cached=Optional.ofNullable(capture(g,id,w,h));
            images.put(id,cached);
            spent+=System.nanoTime()-start;
        }
        if (cached.isEmpty()) return 状态.失败;
        var image=cached.get();
        g.flush();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0,image.getColorTextureId());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        var pose=g.pose().last().pose();
        var quad=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        quad.addVertex(pose,x,y,0).setUv(0,1);
        quad.addVertex(pose,x,y+h,0).setUv(0,0);
        quad.addVertex(pose,x+w,y+h,0).setUv(1,0);
        quad.addVertex(pose,x+w,y,0).setUv(1,1);
        即时网格.绘制(quad);
        RenderSystem.disableBlend();
        return 状态.就绪;
    }
}
