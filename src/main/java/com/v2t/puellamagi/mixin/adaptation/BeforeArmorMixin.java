package com.v2t.puellamagi.mixin.adaptation;

import com.v2t.puellamagi.core.event.护甲结算前事件;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import java.util.Stack;

@Mixin(LivingEntity.class)
abstract class BeforeArmorMixin {
    @Shadow(remap = false) protected Stack<DamageContainer> damageContainers;

    // 两条路径分别传入冷却期伤害差值和正常伤害。NeoForge 的 actuallyHurt 从容器读取伤害。
    @ModifyArg(method = "hurt", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;actuallyHurt(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private float puellamagi$beforeArmor(DamageSource source, float amount) {
        var event = NeoForge.EVENT_BUS.post(new 护甲结算前事件((LivingEntity) (Object) this, source, amount));
        float result = event.isCanceled() ? 0 : Math.max(0, event.getAmount());
        damageContainers.peek().setNewDamage(result);
        return result;
    }
}
