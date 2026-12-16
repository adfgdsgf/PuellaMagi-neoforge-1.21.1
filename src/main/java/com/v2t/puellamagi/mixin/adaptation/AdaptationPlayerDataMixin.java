package com.v2t.puellamagi.mixin.adaptation;

import com.v2t.puellamagi.system.adaptation.适应管理器;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 随原版玩家文件保存，包含自动保存和登出保存。 */
@Mixin(ServerPlayer.class)
public abstract class AdaptationPlayerDataMixin {
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void adaptationSave(CompoundTag tag, CallbackInfo ci) {
        适应管理器.保存((ServerPlayer) (Object) this, tag);
    }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void adaptationLoad(CompoundTag tag, CallbackInfo ci) {
        适应管理器.加载((ServerPlayer) (Object) this, tag);
    }
}
