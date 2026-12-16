// 文件路径: src/main/java/com/v2t/puellamagi/mixin/client/CrosshairGlowColorMixin.java

package com.v2t.puellamagi.mixin.client;

import com.v2t.puellamagi.client.选中目标追踪器;
import com.v2t.puellamagi.core.config.客户端配置;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 准星发光·轮廓颜色 Mixin
 *
 * <h2>原理（1.20.1 实证）</h2>
 * 发光轮廓的颜色取自 {@code Entity.getTeamColor()}（无参、返回 int，默认 0xFFFFFF 白色）。
 * LevelRenderer 渲染 outline 时读它拆成 RGB 设给 outlineBufferSource。本 Mixin 在该方法
 * 返回前拦截：若 this 是"准星选中目标"（{@link 选中目标追踪器}），替换为
 * {@code 客户端配置.获取准星发光颜色()}（玩家可配 RGB）。其余实体不干预，保持原色。
 *
 * <p>与 {@link CrosshairGlowMixin}（决定"是否发光"）配套：一个管亮不亮、一个管什么颜色。
 * 二者都只针对选中的那一个实体生效，纯客户端表现。</p>
 */
@Mixin(Entity.class)
public abstract class CrosshairGlowColorMixin {

    @Inject(method = "getTeamColor", at = @At("RETURN"), cancellable = true)
    private void puellamagi$crosshairGlowColor(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity) (Object) this;
        // 纯客户端表现，仅客户端侧染色；服务端实体不干预（单机下 Entity 类不分端）
        if (!self.level().isClientSide()) return;
        if (选中目标追踪器.是否选中(self)) {
            cir.setReturnValue(客户端配置.获取准星发光颜色());
        }
    }
}
