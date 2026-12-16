// 文件路径: src/main/java/com/v2t/puellamagi/mixin/client/CrosshairGlowMixin.java

package com.v2t.puellamagi.mixin.client;

import com.v2t.puellamagi.client.选中目标追踪器;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 准星发光 Mixin（借原版发光机制实现"选中反馈"）
 *
 * <h2>原理</h2>
 * 原版用 {@code Entity.isCurrentlyGlowing()} 决定是否给实体渲染发光轮廓（旁观者/发光药水那套）。
 * 本 Mixin 在该方法返回前拦截：若 this 是"准星当前指向的目标"（见 {@link 选中目标追踪器}），
 * 强制返回 true，原版渲染管线即自动把它送入 outline buffer、描出贴模型的发光轮廓。
 * 准星移开 → 追踪器不再选中它 → 回落原版逻辑 → 轮廓消失。
 *
 * <h2>为何这样实现（而非自绘）</h2>
 * 复用原版成熟的轮廓渲染（贴合模型、被遮挡正确、性能可控），无需自己写描边着色器/几何。
 * 仅对"选中的那一个实体"返回 true，其余实体走原版判断，开销可忽略。
 *
 * <p>纯客户端表现；开关（crosshairGlow）与是否选中都在 {@link 选中目标追踪器} 内判定。
 * 轮廓颜色由 {@code 客户端配置} 提供，颜色注入在 LevelRenderer 的 getTeamColor 处单独处理。</p>
 */
@Mixin(Entity.class)
public abstract class CrosshairGlowMixin {

    @Inject(method = "isCurrentlyGlowing", at = @At("RETURN"), cancellable = true)
    private void puellamagi$crosshairGlow(CallbackInfoReturnable<Boolean> cir) {
        // 已经在发光的（原版逻辑判 true）无需干预
        if (cir.getReturnValueZ()) return;

        Entity self = (Entity) (Object) this;
        // 准星发光是【纯客户端表现】。单机下服务端线程也会调到本方法（Entity类不分端），
        // 若在服务端侧返回 true，会触发服务端把"发光同步标志"设上并同步给客户端，导致准星
        // 移开后白光残留、需重进才消。故仅在客户端侧应用，服务端实体一律放行。
        if (!self.level().isClientSide()) return;

        if (选中目标追踪器.是否选中(self)) {
            cir.setReturnValue(true);
        }
    }
}
