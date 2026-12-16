package com.v2t.puellamagi.mixin.kekkai.access;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 让 {@code GameRenderer#lightTexture} 可换——「窗口里比走进去暗一大截」的真正开关。
 *
 * <h2>为什么传参给 renderLevel 没有用</h2>
 * {@code LevelRenderer#renderLevel} 的签名里<b>有</b>一个 {@code LightTexture} 参数，
 * 看起来"这一遍用哪张光照表"就由它决定。<b>并非如此</b>——那个参数在方法体内
 * 只被转交给 {@code renderSnowAndRain}（雨雪粒子的亮度），地形一个字节都不读它。
 *
 * <p>真正把光照贴图绑到 2 号纹理槽的是 {@code LightTexture#turnOnLightLayer}：
 *
 * <pre>
 * public void turnOnLightLayer() {
 *     RenderSystem.setShaderTexture(2, this.lightTextureLocation);
 *     ...
 * }
 * </pre>
 *
 * <p>而它是由 {@code GameRenderer} 对<b>自己那个 {@code lightTexture} 字段</b>调的。
 * 于是无论给 {@code renderLevel} 传哪张表，地形采样到的永远是
 * {@code gameRenderer.lightTexture} —— 宿主世界那一份。</p>
 *
 * <h2>这个陷阱为什么特别难看出</h2>
 * 症状（窗口比里面暗）与"根本没建专属表"、"建了但没烤"三者<b>完全同貌</b>。
 * 前两个都能在代码里读出对错，唯独这一个：代码看上去完全正确——表建好了、
 * 烤过了、也传给 renderLevel 了 —— 但那条参数通路从一开始就是死路。
 * 除了逐层追 {@code turnOnLightLayer} 的调用方，没有别的办法发现。
 *
 * <p>沉浸式传送门同样不靠传参：它在 {@code MyGameRenderer} 里用
 * {@code setLightmapTextureManager} 直接替换该字段，并在 {@code MixinGameRenderer}
 * 里为此把字段 {@code @Mutable} 掉。我们撞的是同一面墙，用同一把锤子。</p>
 *
 * <h2>为什么用 {@code @Mutable}</h2>
 * 该字段是 {@code final}。{@code @Mutable} 让 Mixin 去掉 final 标记，
 * 使 setter 能通过字节码校验。与 {@code KekkaiMinecraftAccessor} 同一手法。
 */
@Mixin(GameRenderer.class)
public interface KekkaiGameRendererAccessor {

    @Accessor("lightTexture")
    LightTexture puellamagi$getLightTexture();

    @Mutable
    @Accessor("lightTexture")
    void puellamagi$setLightTexture(LightTexture 光照表);
}
