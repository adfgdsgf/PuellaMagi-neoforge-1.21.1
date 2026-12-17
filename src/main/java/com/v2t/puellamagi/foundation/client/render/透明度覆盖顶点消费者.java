package com.v2t.puellamagi.foundation.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.FastColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 透明度覆盖顶点消费者 —— 把任意渲染内容强制改成指定透明度
 *
 * <h3>用途</h3>
 * <p>包在真实 {@link VertexConsumer} 外层，拦下颜色写入、把 alpha 换成给定值后再转发。
 * 于是"任何本来不透明的绘制"（方块模型、实体模型、自定义几何）都能变成半透明，
 * 而<b>不必改动被绘制内容本身</b>。</p>
 *
 * <h3>为什么不用给方块加半透明材质</h3>
 * <p>方块的渲染类型由方块自身决定（石头是 solid、玻璃是 translucent），
 * 一份材质对应一种类型。要"任意方块都半透明"只能在顶点层动 alpha，
 * 否则得给每种方块各配一份半透明变体——那是典型的逐类型补丁循环。</p>
 *
 * <h3>可复用性</h3>
 * <p>与"命运虚影"无耦合，纯渲染工具。任何"把某段绘制变半透明"的需求都可直接用
 * （残影、预览、幽灵方块、透视轮廓等）。</p>
 */
@OnlyIn(Dist.CLIENT)
public class 透明度覆盖顶点消费者 implements VertexConsumer {

    private final VertexConsumer 委托;

    /** 强制写入的 alpha，取值 0-255 */
    private final int 目标透明度;

    /**
     * @param 委托     真实的顶点消费者（最终接收数据的那个）
     * @param 透明度比例 0.0=全透明，1.0=不透明
     */
    public 透明度覆盖顶点消费者(VertexConsumer 委托, float 透明度比例) {
        this.委托 = 委托;
        this.目标透明度 = (int) (Math.max(0f, Math.min(1f, 透明度比例)) * 255f);
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        return setColor(FastColor.ARGB32.color(r, g, b));
    }

    @Override
    public VertexConsumer setColor(int color) {
        委托.setColor(FastColor.ARGB32.color(目标透明度, color));
        return this;
    }

    @Override
    public void addVertex(float x, float y, float z, int color,
                          float u, float v, int overlay, int light,
                          float nx, float ny, float nz) {
        委托.addVertex(x, y, z, FastColor.ARGB32.color(目标透明度, color),
                u, v, overlay, light, nx, ny, nz);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        委托.addVertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        委托.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        委托.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        委托.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        委托.setNormal(x, y, z);
        return this;
    }
}
