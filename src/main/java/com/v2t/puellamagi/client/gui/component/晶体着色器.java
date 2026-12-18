package com.v2t.puellamagi.client.gui.component;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.v2t.puellamagi.魔法少女模组;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import com.v2t.puellamagi.client.gui.component.斜端进度条.轮廓;
import com.v2t.puellamagi.foundation.client.ui.界面外观.图块;
import net.minecraft.client.renderer.GameRenderer;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

/** 程序随资源包重载。图像只提供原色与轮廓，损伤和出力直接取 HUD 当帧读数。 */
enum 晶体着色器 {
    断面("heart_crystal"), 填充("heart_fill"), 灵思("heart_meditation");

    private final ResourceLocation id;
    private ShaderInstance program;

    晶体着色器(String name) { id = 资源工具.本mod(name); }

    static void 注册(RegisterShadersEvent event) {
        for (var shader : values()) {
            shader.program = null;
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(), shader.id,
                        DefaultVertexFormat.POSITION_TEX), loaded -> shader.program = loaded);
            } catch (IOException error) {
                魔法少女模组.LOGGER.error("无法加载 {}，使用原始纹理", shader.id, error);
            }
        }
    }

    boolean 已加载() { return program != null; }

    static void 绘制灵思(GuiGraphics 画布, 晶体徽记 徽记, float 时间, float 渐入, float 手侧, float 同调) {
        if (!灵思.已加载() || 徽记 == null) return;
        int 宽 = 画布.guiWidth(), 高 = 画布.guiHeight();
        灵思.program.safeGetUniform("Flow").set(时间, 渐入, 手侧, 同调);
        灵思.program.safeGetUniform("Aspect").set((float) 宽 / 高);
        灵思.绘制(画布, 徽记.图像(), 轮廓.矩形(0, 0, 宽, 高));
    }

    static void 绘制徽记(GuiGraphics g, 晶体徽记 icon, int x, int y, int size, float damage) {
        var tint = icon.色彩();
        if (断面.program == null || (damage <= 0 && !tint.启用())) {
            icon.图像().显示(g, x, y, size, size, 1, 1 - .72f * damage);
            return;
        }
        断面.program.safeGetUniform("Damage").set(damage);
        断面.program.safeGetUniform("Vibrance").set(tint.中心X(), tint.中心Y(), tint.内层(), tint.外层());
        断面.绘制(g, icon.图像(), 轮廓.矩形(x, y, size, size));
    }

    static void 绘制填充(GuiGraphics g, 图块 fill, 轮廓 shape) {
        填充.绘制(g, fill, shape);
    }

    private void 绘制(GuiGraphics g, 图块 texture, 轮廓 shape) {
        float u = (float) texture.u() / texture.原宽(), v = (float) texture.v() / texture.原高();
        float du = (float) texture.宽() / texture.原宽(), dv = (float) texture.高() / texture.原高();
        float topU = u + du, bottomU = topU;
        if (program == null) {
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
        } else {
            RenderSystem.setShader(() -> program);
            if (this == 填充) {
                // 以高度归一化，保证反光宽度不会随进度一起伸缩。
                topU = shape.上长() / shape.高();
                bottomU = shape.下长() / shape.高();
                program.safeGetUniform("Span").set(topU, bottomU);
                program.safeGetUniform("Region").set(u, v, du, dv);
                u = v = 0;
                dv = 1;
            }
        }
        RenderSystem.setShaderTexture(0, texture.图());
        RenderSystem.enableBlend();
        try {
            float top = shape.顶边(), bottom = top + shape.高();
            float a = shape.上起点(), b = shape.下起点();
            var pose = g.pose().last().pose();
            var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            quad.addVertex(pose, a, top, 0).setUv(u, v);
            quad.addVertex(pose, b, bottom, 0).setUv(u, v + dv);
            quad.addVertex(pose, b + shape.下长(), bottom, 0).setUv(bottomU, v + dv);
            quad.addVertex(pose, a + shape.上长(), top, 0).setUv(topU, v);
            即时网格.绘制(quad);
        } finally {
            RenderSystem.disableBlend();
        }
    }
}
