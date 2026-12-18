package com.v2t.puellamagi.mixin.diagnostic;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.v2t.puellamagi.diagnostic.ActionTrace;
import com.v2t.puellamagi.diagnostic.Intervention;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class MotionTraceMixin {
    // 只清除 moveRelative 实际将要添加的速度分量。其余速度来源不变。
    @ModifyArg(method="moveRelative",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/phys/Vec3;add(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"),index=0)
    private Vec3 relativeAcceleration(Vec3 delta) {
        return delta.lengthSqr()>0 && ActionTrace.intercept(this,Intervention.NO_RELATIVE) ? Vec3.ZERO : delta;
    }

    @Inject(method="move",at=@At("HEAD"))
    private void beforeMove(MoverType type, Vec3 requested, CallbackInfo ci, @Share("origin") LocalRef<Vec3> origin) {
        if (ActionTrace.tracked(this)) origin.set(((Entity)(Object)this).position());
    }

    @Inject(method="move",at=@At("RETURN"))
    private void afterMove(MoverType type, Vec3 requested, CallbackInfo ci, @Share("origin") LocalRef<Vec3> origin) {
        if (origin.get()!=null) ActionTrace.moved((Entity)(Object)this,type,origin.get());
    }
}
