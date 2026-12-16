package com.v2t.puellamagi.mixin.kekkai.access;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 借渲染器画别的世界时，临时摘掉它的<b>半透明后处理链</b>。
 *
 * <h2>为什么必须摘</h2>
 * 「绚丽」画质（fabulous）下 {@code LevelRenderer} 会走一条多缓冲的半透明合成流程：
 * 它把半透明内容分别画进 {@code translucentTarget / itemEntityTarget / particlesTarget}
 * 等几张<b>自己持有的</b>附加画布，最后由 {@code transparencyChain} 合成回主画布。
 *
 * <p>那个"合成回主画布"是<b>写死指向 {@code mc.getMainRenderTarget()}</b> 的整屏操作。
 * 而我们借用渲染器时正把主画布指向离屏缓冲，于是这条链会在窗口渲染的中途
 * 做一次全屏合成——把结界维度的半透明层糊满整张缓冲，窗口里就成了一片糊。
 * 更麻烦的是它还依赖那几张附加画布与主画布尺寸严格一致，尺寸校验失败时
 * 直接抛异常在渲染线程里。</p>
 *
 * <p>置 {@code null} 之后 {@code renderLevel} 走的是普通（fast/fancy）路径：
 * 半透明内容直接画在当前绑定的画布上。窗口里看到的水与冰会少一层排序，
 * 这点差别在一小片窗户里看不出来，而它换来的是这条路在所有画质设定下都成立。</p>
 *
 * <p>沉浸式传送门在 {@code MyGameRenderer} 里做的是同一件事
 * （{@code portal_setTransparencyShader(null)} 前后成对），可见这不是取巧。</p>
 */
@Mixin(LevelRenderer.class)
public interface KekkaiLevelRendererAccessor {

    @Nullable
    @Accessor("transparencyChain")
    PostChain puellamagi$getTransparencyChain();

    @Accessor("transparencyChain")
    void puellamagi$setTransparencyChain(@Nullable PostChain 链);
}
