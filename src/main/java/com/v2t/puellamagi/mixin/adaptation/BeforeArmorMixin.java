package com.v2t.puellamagi.mixin.adaptation;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.v2t.puellamagi.core.event.护甲结算前事件;
import com.v2t.puellamagi.core.event.本次防护;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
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
        if (result > 0 && event.防护() != null) event.防护().开始(damageContainers.peek());
        damageContainers.peek().setNewDamage(result);
        return result;
    }

    @Shadow protected float lastHurt;

    @ModifyArgs(method = "getDamageAfterArmorAbsorb", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/damagesource/CombatRules;getDamageAfterAbsorb(Lnet/minecraft/world/entity/LivingEntity;FLnet/minecraft/world/damagesource/DamageSource;FF)F"))
    private void puella$localArmor(Args args) {
        if (damageContainers.empty()) return;
        var guard = 本次防护.查询(damageContainers.peek());
        if (guard == null) return;
        args.set(3, guard.护甲(args.get(3)));
        args.set(4, guard.韧性(args.get(4)));
    }

    // 只对参与末段抵御的命中延后扣耐久。装备和附魔仍由游戏处理一次。
    @WrapWithCondition(method = "getDamageAfterArmorAbsorb", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtArmor(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private boolean puella$deferWear(LivingEntity target, DamageSource source, float amount) {
        if (damageContainers.empty()) return true;
        var guard = 本次防护.查询(damageContainers.peek());
        if (guard == null) return true;
        guard.暂存磨损(amount);
        return false;
    }

    @Inject(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/WalkAnimationState;setSpeed(F)V"))
    private void puella$saveCooldown(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir,
            @Share("cooldown") LocalIntRef cooldown, @Share("last") LocalFloatRef last) {
        cooldown.set(((LivingEntity)(Object)this).invulnerableTime);
        last.set(lastHurt);
    }

    // 在两条实际扣血分支汇入原版受击反馈前返回。黄心吸收至零不属于完全抵御。
    @Inject(method = "hurt", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/world/entity/LivingEntity;actuallyHurt(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private void puella$finishHit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir,
            @Share("cooldown") LocalIntRef cooldown, @Share("last") LocalFloatRef last) {
        var current = damageContainers.peek();
        var guard = 本次防护.结束(current);
        if (guard == null || !guard.完全挡下()) return;
        lastHurt = last.get();
        ((LivingEntity)(Object)this).invulnerableTime = cooldown.get();
        damageContainers.pop();
        cir.setReturnValue(false);
    }
}
