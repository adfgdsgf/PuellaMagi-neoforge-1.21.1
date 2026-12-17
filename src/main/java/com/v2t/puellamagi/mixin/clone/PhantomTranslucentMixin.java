package com.v2t.puellamagi.mixin.clone;

import com.v2t.puellamagi.client.clone.分身实体;
import com.v2t.puellamagi.foundation.client.render.半透明缓冲包装;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 虚影半透明（渲染入口换缓冲）
 *
 * <p>职责：只做拦截与转发——把渲染方法收到的缓冲源换成
 * {@link 半透明缓冲包装}。半透明怎么实现全在包装类里，本类不含渲染逻辑。</p>
 *
 * <h3>为什么拦这里</h3>
 * <p>{@code LivingEntityRenderer.render} 是<b>整个实体渲染的唯一入口</b>：
 * 基础模型与所有渲染层（含其它 mod 注册的犄角/尾巴/饰品层）都在它内部、
 * 从它收到的这个缓冲源索要缓冲。在入口换掉，就覆盖了全部层，
 * 无需认识任何具体层，也无需为任何 mod 写适配。</p>
 *
 * <h3>为什么不再用「报告隐身」那条巧路</h3>
 * <p>原版有条现成的半透明路径（队友隐身但对自己可见），只要实体报告隐身即可命中。
 * 但它的前提是 {@code isInvisible()} 为 true，而<b>大量 mod 的渲染层写着「隐身就不画」</b>
 * —— 结果是 mod 加的部件<b>整个消失</b>，而非变半透明。
 * 那条路省事但恰好破坏了兼容性要求，故废弃。</p>
 *
 * <p>非虚影实体：{@code 是否虚影()} 为 false，原样返回传入值，
 * 分身与所有其它生物的渲染<b>零影响</b>。</p>
 */
@Mixin(LivingEntityRenderer.class)
public class PhantomTranslucentMixin {

    /**
     * 把缓冲源换成半透明包装（仅虚影载体）。
     *
     * @param 原缓冲源 原版传入的缓冲源
     * @param 实体     正在渲染的实体（用于判定是否虚影）
     * @return 虚影→包装后的缓冲源；其余→原样
     */
    @ModifyVariable(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            argsOnly = true
    )
    private MultiBufferSource puellamagi$wrapBufferForPhantom(MultiBufferSource 原缓冲源,
                                                              LivingEntity 实体) {
        if (实体 instanceof 分身实体 分身 && 分身.是否虚影()) {
            return new 半透明缓冲包装(原缓冲源, 分身实体.虚影透明度);
        }
        return 原缓冲源;
    }
}
