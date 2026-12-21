package com.v2t.puellamagi.mixin.combat;

import com.v2t.puellamagi.foundation.combat.武器攻击;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
abstract class WeaponInventoryMixin {
    @Shadow public int selected;
    @Shadow @org.spongepowered.asm.mixin.Final public net.minecraft.world.entity.player.Player player;

    @Inject(method="dropAll", at=@At("HEAD"))
    private void puellamagi$dropWeapon(CallbackInfo ci) {
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
            com.v2t.puellamagi.system.skill.技能武器.随背包掉落(serverPlayer);
    }

    @Inject(method="getSelected", at=@At("HEAD"), cancellable=true)
    private void puellamagi$readSelected(CallbackInfoReturnable<ItemStack> cir) {
        var held=武器攻击.读(this,EquipmentSlot.MAINHAND);
        if(held!=null) cir.setReturnValue(held);
    }

    @Inject(method="getItem", at=@At("HEAD"), cancellable=true)
    private void puellamagi$readSlot(int index,CallbackInfoReturnable<ItemStack> cir) {
        if(index!=selected && index!=Inventory.SLOT_OFFHAND) return;
        var held=武器攻击.读(this,index==selected?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
        if(held!=null) cir.setReturnValue(held);
    }

    @Inject(method="setItem", at=@At("HEAD"), cancellable=true)
    private void puellamagi$writeSlot(int index,ItemStack stack,CallbackInfo ci) {
        if(index!=selected && index!=Inventory.SLOT_OFFHAND) return;
        if(武器攻击.写(this,index==selected?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND,stack)) ci.cancel();
    }
}
