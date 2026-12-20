package com.v2t.puellamagi.foundation.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Vector3f;

import java.util.List;

/** 拾取、物品操纵与织命共用材质、双股曲线、截面和流光。 */
public final class 牵引丝线 {
    // 光丝的横截面随视线变换，不应把它的朝向当作漫反射法线。
    // 光晕与线芯共面。保留场景深度测试，但不让半透明光晕自己写入深度遮掉线芯。
    public static final RenderType SILK = RenderType.create("puellamagi_silk", DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS, 1536, false, true, RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(ClientHooks.ClientEvents::getEntityTranslucentUnlitShader))
                    .setTextureState(new RenderStateShard.TextureStateShard(ResourceLocation.withDefaultNamespace("textures/misc/white.png"),false,false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));

    private 牵引丝线() {}

    public static void draw(PoseStack stack, MultiBufferSource buffers, Vector3f palm, float time, float focus, int color) {
        draw(stack, buffers, palm, time, focus, color, 1, 1, false);
    }

    public static void draw(PoseStack stack, MultiBufferSource buffers, Vector3f palm, float time, float focus, int color, float opacity, float diameter, boolean fromHand) {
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
            float width = 宽度(strand, length) * diameter;
            for (int i = 1; i <= count; i++) {
                float t = (float)i/count;
                float bend = t*(1-t)*4;
                if (fromHand) bend *= 出线轨迹.缓动(t * 3);
                float wave = t * 6.3f + time * 2.6f;
                b.set(palm).mul(1-t).fma(sign * spread * Mth.cos(wave) * bend, side)
                        .fma(sign * spread * Mth.sin(wave) * bend, up);
                b.y -= sag*bend;
                float w0 = width * (fromHand ? 引出倍率(length*(i-1)/count) : 1);
                float w1 = width * (fromHand ? 引出倍率(length*t) : 1);
                线段(out,pose,a,b,side,w0,w1,t,time,color,opacity);
                线段(out,pose,a,b,up,w0,w1,t,time,color,opacity);
                a.set(b);
            }
        }
    }

    public enum 端点 { 固定, 引出, 自由 }

    /** 绷紧后由物理路径确定轮廓。双股合拢为同一截面，流光按总里程推进，过切点时不重启。 */
    public static void 沿路径(PoseStack stack, MultiBufferSource buffers, Vec3 view, List<Vec3> pivots,
                            Vec3 start, Vec3 end, float time, int color, float opacity, float diameter, 端点 root) {
        路径(stack,buffers,view,pivots,start,end,time,color,opacity,diameter,root,false);
    }

    public static void 垂线(PoseStack stack,MultiBufferSource buffers,Vec3 view,List<Vec3> path,
                          float time,int color,float opacity,float diameter,boolean detached) {
        路径(stack,buffers,view,path.subList(1,path.size()-1),path.getFirst(),path.getLast(),
                time,color,opacity,diameter,detached ? 端点.自由 : 端点.固定,true);
    }

    private static void 路径(PoseStack stack, MultiBufferSource buffers, Vec3 view, List<Vec3> pivots,
                           Vec3 start, Vec3 end, float time, int color, float opacity, float diameter,
                           端点 root,boolean looseEnd) {
        float length = (float) 绕线路径.长度(start, end, pivots);
        if (length < .01f || !Float.isFinite(length)) return;
        var out = buffers.getBuffer(SILK);
        var pose = stack.last();
        var a = start.subtract(view).toVector3f();
        var b = new Vector3f();
        float width = (宽度(0, length) + 宽度(1, length)) * diameter;
        float traveled = 0;
        for (int i = 0; i <= pivots.size(); i++) {
            var next = i == pivots.size() ? end : pivots.get(i);
            float span = (float) start.distanceTo(next);
            if (span < 1e-6f) continue;
            var axis = next.subtract(start).normalize().toVector3f();
            // 截面朝向观察者，让不同走向的光丝保持一致的可见线径。
            var side = axis.cross(a,new Vector3f());
            if (side.lengthSquared()<1e-8f) side.set(1,0,0);
            else side.normalize();
            int steps = Math.clamp((int) Math.ceil(span * 12), 1, 64);
            var origin = start.subtract(view).toVector3f();
            for (int j = 1; j <= steps; j++) {
                float offset = span * j / steps;
                b.set(origin).fma(offset, axis);
                float t = (traveled + offset) / length;
                // 自由端沿材料逐渐变细、变暗，固定端始终保持完整线径。
                float fade = 1;
                if (looseEnd) {
                    float mid = traveled + offset - span/(2*steps);
                    float distance = root == 端点.自由 ? Math.min(mid,length-mid) : length-mid;
                    fade = Mth.clamp(distance / Math.min(.28f,length*.45f),0,1);
                }
                float w = width*(.35f+.65f*fade);
                float gain = opacity*(.18f+.82f*fade);
                float w0 = root != 端点.引出 ? w : w * 引出倍率(traveled + offset - span/steps);
                float w1 = root != 端点.引出 ? w : w * 引出倍率(traveled + offset);
                // 近眼时限制的是光带的视角宽度，避免透视放大把光丝铺成三角面。
                w0=Math.min(w0,a.length()*width);
                w1=Math.min(w1,b.length()*width);
                线段(out,pose,a,b,side,w0*1.35f,w1*1.35f,t,time,color,gain*.22f);
                线段(out,pose,a,b,side,w0*.55f,w1*.55f,t,time,color,gain);
                a.set(b);
            }
            traveled += span;
            start = next;
        }
    }

    /** 从掉落物下缘向上收拢，缠绕与直线共用材质和截面。 */
    public static void wind(PoseStack stack, MultiBufferSource buffers, float wound, float tension, int color, float time) {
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
            线段(out, stack.last(), a, b, up, .015f, u, time, color, 1);
            线段(out, stack.last(), a, b, radial, .012f, u, time, color, 1);
            if (u >= wound) break;
            a.set(b);
        }
    }

    public static float 宽度(int strand, float length) {
        return (strand == 0 ? .0065f : .0038f) * (1 + .14f * Math.min(length, 4));
    }

    public static void 线段(VertexConsumer out, PoseStack.Pose pose, Vector3f a, Vector3f b,
                          Vector3f normal, float width, float t, float time, int color, float opacity) {
        线段(out,pose,a,b,normal,width,width,t,time,color,opacity);
    }

    private static float 引出倍率(float distance) {
        return .14f + .86f * 出线轨迹.缓动(distance / 1.6f);
    }

    private static void 线段(VertexConsumer out, PoseStack.Pose pose, Vector3f a, Vector3f b,
                          Vector3f normal, float startWidth, float endWidth, float t, float time, int color, float opacity) {
        if (opacity <= 0) return;
        float pulse = .5f + .5f * Mth.cos(t * 12 - time * 8);
        int core = (int)(255 * opacity) << 24 | (pulse > .8f ? 0xedfcff : color & 0xffffff);
        int rim = (int)(144 * opacity) << 24 | 0x203bd8;
        for (int sign = -1; sign <= 1; sign += 2) {
            vertex(out, pose, a, normal, 0, core);
            vertex(out, pose, b, normal, 0, core);
            vertex(out, pose, b, normal, endWidth * sign, rim);
            vertex(out, pose, a, normal, startWidth * sign, rim);
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, Vector3f v, Vector3f dir, float d, int tint) {
        out.addVertex(pose, v.x + dir.x*d, v.y + dir.y*d, v.z + dir.z*d)
                .setColor(tint).setUv(.5f, .5f).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, dir.x, dir.y, dir.z);
    }
}
