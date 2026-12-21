package com.v2t.puellamagi.mixin.combat;

import com.v2t.puellamagi.foundation.combat.武器攻击;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class WeaponHandMixin {
    @Inject(method="getAttackStrengthScale", at=@At("HEAD"), cancellable=true)
    private void puellamagi$skillCharge(float partial, CallbackInfoReturnable<Float> cir) {
        if (武器攻击.完整效能(this)) cir.setReturnValue(1f);
    }

    @Inject(method="getItemBySlot", at=@At("HEAD"), cancellable=true)
    private void puellamagi$readHand(EquipmentSlot slot,CallbackInfoReturnable<ItemStack> cir) {
        var held=武器攻击.读(this,slot);
        if(held!=null) cir.setReturnValue(held);
    }

    @Inject(method="setItemSlot", at=@At("HEAD"), cancellable=true)
    private void puellamagi$writeHand(EquipmentSlot slot,ItemStack stack,CallbackInfo ci) {
        if(武器攻击.写(this,slot,stack)) ci.cancel();
    }
}
