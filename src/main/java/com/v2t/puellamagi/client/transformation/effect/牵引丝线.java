package com.v2t.puellamagi.client.transformation.effect;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** 仅负责掌心到物品的连线。以物品为原点，两端始终钉在同一帧的真实挂点上。 */
final class 牵引丝线 {
    private static final RenderType SILK = RenderType.entityTranslucentEmissive(
            ResourceLocation.withDefaultNamespace("textures/misc/white.png"));

    private 牵引丝线() {}

    static void draw(PoseStack stack, MultiBufferSource buffers, Vector3f palm, float time, float focus, int color) {
        float length = palm.length();
        if (length < .01f || !Float.isFinite(length)) return;
        var out = buffers.getBuffer(SILK);
        var pose = stack.last();
        int count = Math.clamp((int)(length * 12), 16, 64);
        var axis = new Vector3f(palm).normalize();
        var side = new Vector3f(axis.z, 0, -axis.x);
        if (side.lengthSquared() < .0001f) side.set(1, 0, 0);
        side.normalize();
        var up = axis.cross(side, new Vector3f());
        var a = new Vector3f();
        var b = new Vector3f();
        float spread = Math.min(.13f, length * .18f) * (1 - .52f * focus);
        float sag = Math.min(.30f, length * .30f) * (1 - .72f * focus);
        for (int strand = 0; strand < 2; strand++) {
            a.set(palm);
            float sign = strand == 0 ? 1 : -1;
            float width = (strand == 0 ? .0065f : .0038f) * (1 + .14f * Math.min(length, 4));
            for (int i = 1; i <= count; i++) {
                float t = (float)i/count;
                float bend = t*(1-t)*4;
                float wave = t * 6.3f + time * 2.6f;
                b.set(palm).mul(1-t).fma(sign * spread * Mth.cos(wave) * bend, side)
                        .fma(sign * spread * Mth.sin(wave) * bend, up);
                b.y -= sag*bend;
                float pulse = .5f + .5f * Mth.cos(t * 12 - time * 8);
                int core = pulse > .8f ? 0xffedfcff : color | 0xff000000;
                ribbon(out, pose, a, b, side, width, core);
                ribbon(out, pose, a, b, up, width, core);
                a.set(b);
            }
        }
    }

    /** 从掉落物下缘向上收拢，缠绕与直线共用材质和截面。 */
    static void wind(PoseStack stack, MultiBufferSource buffers, float wound, float tension, int color) {
        if (wound <= 0) return;
        var out = buffers.getBuffer(SILK);
        float radius = .26f - .055f * tension;
        var up = new Vector3f(0, 1, 0);
        var a = new Vector3f(radius, -.09f, 0);
        var b = new Vector3f();
        var radial = new Vector3f();
        int segments = 48;
        for (int i = 1; i <= segments; i++) {
            float u = Math.min(wound, (float)i / segments);
            float angle = u * Mth.TWO_PI * 2;
            radial.set(Mth.cos(angle), 0, Mth.sin(angle));
            b.set(radial).mul(radius).add(0, -.09f + u * .42f, 0);
            int tint = (i % 5 == 0 ? 0xffedfcff : 0xff000000 | color);
            ribbon(out, stack.last(), a, b, up, .015f, tint);
            ribbon(out, stack.last(), a, b, radial, .012f, tint);
            if (u >= wound) break;
            a.set(b);
        }
    }

    private static void ribbon(VertexConsumer out, PoseStack.Pose pose, Vector3f a, Vector3f b,
                               Vector3f normal, float width, int core) {
        for (int sign = -1; sign <= 1; sign += 2) {
            float edge = width * sign;
            vertex(out, pose, a, normal, 0, core);
            vertex(out, pose, b, normal, 0, core);
            vertex(out, pose, b, normal, edge, 0x90203bd8);
            vertex(out, pose, a, normal, edge, 0x90203bd8);
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, Vector3f v, Vector3f dir, float d, int tint) {
        out.addVertex(pose, v.x + dir.x*d, v.y + dir.y*d, v.z + dir.z*d)
                .setColor(tint).setUv(.5f, .5f).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, dir.x, dir.y, dir.z);
    }
}
