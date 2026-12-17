package com.v2t.puellamagi.client.transformation.effect;

import com.mojang.blaze3d.vertex.PoseStack;
import com.v2t.puellamagi.foundation.client.render.牵引丝线;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** 两段交错的细弧托住物品，操作时收紧、增亮。 */
public final class 牵引光丝 {
    private 牵引光丝() {}

    public static void draw(PoseStack stack, MultiBufferSource buffers, float time, int color, float focus, Vector3f palm) {
        牵引丝线.draw(stack, buffers, palm, time, focus, color);
        var glow = new 辉光(stack, buffers.getBuffer(RenderType.lightning()), time, color);
        if (focus > .01f) {
            glow.diamond(palm.x, palm.y, palm.z, .017f * focus, focus);
        }
        stack.pushPose();
        try {
            stack.translate(0, -.19f, 0);
            stack.mulPose(Axis.XP.rotationDegrees(17));
            float radius = .184f - focus * .025f;
            for (int i = 0; i < 3; i++) {
                float phase = time * 1.55f + Mth.TWO_PI * i / 3;
                glow.diamond(radius * Mth.cos(phase), 0, radius * Mth.sin(phase), .012f, .98f);
                for (int j = 0; j < 16; j++) {
                    float a = phase - j * .11f, b = a - .11f;
                    float power = (1 - j / 16f) * (.62f + .34f * focus);
                    float r = radius + .013f;
                    for (int sign = -1; sign <= 1; sign += 2) {
                        float h = sign * .011f;
                        glow.vertex(radius * Mth.cos(a), 0, radius * Mth.sin(a), power);
                        glow.vertex(radius * Mth.cos(b), 0, radius * Mth.sin(b), power);
                        glow.vertex(r * Mth.cos(b), h, r * Mth.sin(b), .04f);
                        glow.vertex(r * Mth.cos(a), h, r * Mth.sin(a), .04f);
                    }
                }
            }
        } finally {
            stack.popPose();
        }
    }

    public static void contact(PoseStack stack, MultiBufferSource buffers, Vector3f point,
                               float time, float power, int color) {
        var glow = new 辉光(stack, buffers.getBuffer(RenderType.lightning()), time, color);
        for (int i = 0; i < 7; i++) {
            float a = Mth.TWO_PI * i / 7;
            float r = .035f + .18f * (1 - power);
            glow.diamond(point.x + r*Mth.cos(a), point.y + r*Mth.sin(a), point.z + .045f,
                    .026f * power, power);
        }
    }
}
