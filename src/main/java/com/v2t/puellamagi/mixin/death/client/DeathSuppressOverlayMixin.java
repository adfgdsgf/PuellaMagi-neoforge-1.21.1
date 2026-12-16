package com.v2t.puellamagi.mixin.death.client;

import com.v2t.puellamagi.system.death.死亡抑制管理器;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 死亡抑制 · 客户端表现（二）：不泛红
 *
 * <p>原版对"将死"实体叠红色受伤覆盖层（{@code getWhiteOverlayProgress}），
 * 同样是纯客户端本地表现，与服务端是否发死亡包无关。被抑制死亡的玩家归零即可。</p>
 *
 * <p>判据来自服务端同步的结论，本 Mixin 不认识任何具体成因。</p>
 */
@Mixin(LivingEntityRenderer.class)
public abstract class DeathSuppressOverlayMixin<T extends LivingEntity, M extends EntityModel<T>> {

    @Inject(method = "getWhiteOverlayProgress", at = @At("HEAD"), cancellable = true)
    private void puellamagi$suppressRedOverlay(T entity, float partialTicks,
                                               CallbackInfoReturnable<Float> cir) {
        if (entity instanceof Player player && 死亡抑制管理器.客户端是否抑制死亡(player)) {
            cir.setReturnValue(0.0F);
        }
    }
}
