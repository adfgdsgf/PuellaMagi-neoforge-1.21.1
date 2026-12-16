package com.v2t.puellamagi.mixin.kekkai.access;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 让 {@code Minecraft#mainRenderTarget} 可换——把一整帧世界渲染<b>改道</b>到离屏缓冲。
 *
 * <h2>为什么只 bindWrite 我的缓冲不够</h2>
 * 直觉做法是：绑定自己的 FBO，然后调 {@code renderLevel}，画完再绑回来。
 * 但 {@code LevelRenderer#renderLevel} 内部<b>自己会去问 {@code mc.getMainRenderTarget()}</b>
 * 并重新绑定它（实体描边、半透明链、以及若干处 {@code bindWrite}）。
 * 于是渲染进行到一半，输出就被它自己切回了主画布——
 * 表现是"结界维度的地形直接糊在整个屏幕上"，而不是待在窗口里。
 *
 * <p>故必须让它<b>问到的就是</b>我那张缓冲。换指针是唯一能覆盖所有内部
 * {@code getMainRenderTarget()} 调用点的办法，也是沉浸式传送门在
 * {@code RendererUsingFrameBuffer} 里做的同一件事。</p>
 *
 * <h2>为什么用 {@code @Mutable}</h2>
 * 该字段是 {@code final}。{@code @Mutable} 去掉 final 标记好让 setter 通过字节码校验，
 * 与 {@code KekkaiMinecraftAccessor} 换渲染器是同一手法，不涉及反射。
 *
 * <p>换出去之后<b>必须在 finally 里换回来</b>：留着不还，此后整个游戏的画面
 * （含 GUI）都会画进那张离屏纹理，屏幕上什么都不剩。</p>
 */
@Mixin(Minecraft.class)
public interface KekkaiMainTargetAccessor {

    @Mutable
    @Accessor("mainRenderTarget")
    void puellamagi$setMainRenderTarget(RenderTarget 画布);
}
