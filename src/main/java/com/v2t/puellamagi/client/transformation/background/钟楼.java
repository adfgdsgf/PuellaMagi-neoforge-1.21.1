package com.v2t.puellamagi.client.transformation.background;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.v2t.puellamagi.client.transformation.model.骨骼动作.曲线;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** 以画面高度为单位。两侧齿轮随时轮反转，表针和齿轮在时停段同时静止。 */
record 钟楼(星幕 sky, int brass, 曲线 rotation, 曲线 light) implements 演出背景 {
    @Override
    public void draw(GuiGraphics g, int width, int height, float time, float yaw, float pitch) {
        sky.draw(g, width, height, time, yaw, pitch);
        float turn = rotation.at(time, 1);
        float flash = Math.clamp(light.at(time, 1), 0f, 1f);
        float drift = .045f * Mth.sin(yaw * Mth.DEG_TO_RAD);
        var out = g.bufferSource().getBuffer(RenderType.gui());
        var m = new Matrix4f(g.pose().last().pose()).translate(width * .5f, height * .5f, 2)
                .scale(height, height, 1);
        for (int side = -1; side <= 1; side += 2) {
            var wheel = new 表盘(out, m, side * .69f + drift, -side * .28f - pitch * .002f);
            wheel.gear(.39f, -turn * .73f, sky.shine(), brass);
            var pinion = new 表盘(out, m, side * .80f + drift, side * .275f - pitch * .002f);
            pinion.gear(.195f, turn * 1.46f, sky.shine(), brass);
        }
        var clock = new 表盘(out, m, drift * .45f, -pitch * .001f);
        clock.face(.56f, turn, sky.shine(), brass, flash);
    }

    /** 从十二点顺时针计角。相邻扇区共用同一对端点，薄环和刻度在不同 GUI 倍率下等宽。 */
    private record 表盘(VertexConsumer out, Matrix4f matrix, float x, float y) {
        private static int tint(int rgb, float alpha) {
            return rgb | (Math.clamp(Math.round(255 * alpha), 0, 255) << 24);
        }

        private void point(float r, float angle, int color) {
            out.addVertex(matrix, x + r * Mth.sin(angle), y - r * Mth.cos(angle), 0).setColor(color);
        }

        private void band(float inner, float outer, float a, float b, int from, int to) {
            point(inner, a, from);
            point(inner, b, from);
            point(outer, b, to);
            point(outer, a, to);
        }

        private void ring(float r, float width, int from, int to) {
            int count = Math.max(48, Math.round(r * 320));
            float step = Mth.TWO_PI / count;
            for (int i = 0; i < count; i++)
                band(r, r + width, step * i, step * (i + 1), from, to);
        }

        private void marks(int count, float angle, float inner, float outer, float fraction, int color) {
            float step = Mth.TWO_PI / count;
            float half = step * fraction * .5f;
            for (int i = 0; i < count; i++) {
                float a = angle + i * step;
                band(inner, outer, a - half, a + half, color, color);
            }
        }

        void gear(float r, float angle, int violet, int brass) {
            int rim = tint(violet, .21f);
            int shadow = tint(0x07051a, .53f);
            int teeth = Math.round(72 * r);
            ring(.78f * r, .15f * r, shadow, shadow);
            ring(.78f * r, .006f * r, rim, rim);
            ring(.916f * r, .014f * r, rim, rim);
            marks(teeth, angle, .93f * r, r, .48f, shadow);
            marks(teeth, angle, .989f * r, r, .48f, rim);
            marks(8, angle, .23f * r, .78f * r, .105f, shadow);
            marks(8, angle, .22f * r, .78f * r, .012f, rim);
            ring(.14f * r, .09f * r, shadow, shadow);
            ring(.225f * r, .009f * r, tint(brass, .38f), rim);
        }

        void face(float r, float turn, int violet, int brass, float flash) {
            int pearl = tint(violet, .40f + .25f * flash);
            int gold = tint(brass, .61f + .29f * flash);
            float origin = turn / 12;
            ring(.75f * r, .25f * r, tint(violet, 0), tint(violet, .13f + .1f * flash));
            ring(r, .12f * r, tint(violet, .21f), tint(violet, 0));
            ring(r, .0025f, gold, gold);
            ring(r + .012f, .0015f, pearl, pearl);
            ring(.88f * r, .0016f, pearl, pearl);
            ring(.70f * r, .0012f, pearl, pearl);
            marks(120, origin, .966f * r, .99f * r, .09f, pearl);
            marks(60, origin, .93f * r, .99f * r, .065f, gold);
            marks(12, origin, .885f * r, r, .03f, gold);
            for (int i = 0; i < 12; i++) {
                float a = origin + i * Mth.TWO_PI / 12;
                needle(.735f * r, .80f * r, .87f * r, a, .025f, gold, pearl);
            }
            needle(0, .43f * r, .97f * r, turn - 1.12f, .028f, pearl, gold);
            needle(0, .48f * r, .76f * r, origin + 1.18f, .048f, pearl, gold);
        }

        private void needle(float start, float waist, float tip, float a, float half, int edge, int center) {
            point(start, a, edge);
            point(waist, a + half, center);
            point(tip, a, edge);
            point(waist, a - half, center);
        }
    }
}
