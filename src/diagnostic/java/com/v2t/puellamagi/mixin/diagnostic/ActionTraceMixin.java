package com.v2t.puellamagi.mixin.diagnostic;

import com.v2t.puellamagi.diagnostic.ActionTrace;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class ActionTraceMixin {
    @Inject(method="getItemInHand",at=@At("RETURN"))
    private void selectedItem(InteractionHand hand,CallbackInfoReturnable<ItemStack> ci) {
        ActionTrace.read(this,hand,ci.getReturnValue());
    }

    @Inject(method="getMainHandItem",at=@At("RETURN"))
    private void mainItem(CallbackInfoReturnable<ItemStack> ci) {
        ActionTrace.read(this, InteractionHand.MAIN_HAND, ci.getReturnValue());
    }

    @Inject(method="getOffhandItem",at=@At("RETURN"))
    private void offItem(CallbackInfoReturnable<ItemStack> ci) {
        ActionTrace.read(this, InteractionHand.OFF_HAND, ci.getReturnValue());
    }

    @Inject(method="startUsingItem",at=@At("HEAD"))
    private void initialUse(CallbackInfo ci,@Share("busy") LocalBooleanRef busy) {
        busy.set(((LivingEntity)(Object)this).isUsingItem());
    }

    @Inject(method="startUsingItem",at=@At("RETURN"))
    private void using(InteractionHand hand, CallbackInfo ci,@Share("busy") LocalBooleanRef busy) {
        var entity=(LivingEntity)(Object)this;
        if (!busy.get() && entity.isUsingItem()) ActionTrace.hand(this,"using",entity.getUsedItemHand());
    }

    @Inject(method="swing(Lnet/minecraft/world/InteractionHand;Z)V",at=@At("RETURN"))
    private void swing(InteractionHand hand,boolean broadcast,CallbackInfo ci) {
        ActionTrace.hand(this,"swing",hand);
    }
}
