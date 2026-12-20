package com.v2t.puellamagi.mixin.physics;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.v2t.puellamagi.api.access.I受力移动;
import com.v2t.puellamagi.system.heartseed.weave.physics.丝线承载;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.BiConsumer;

/** 按接触行程取得受力后的移动请求，再观察原版实际裁剪结果。 */
@Mixin(Entity.class)
public abstract class ImpactMovementMixin implements I受力移动 {
    @Unique private BiConsumer<Vec3, Vec3> puellamagi$impact;

    @Override public Runnable puellamagi$监听移动(BiConsumer<Vec3, Vec3> listener) {
        puellamagi$impact = listener;
        return () -> {
            if (puellamagi$impact == listener) puellamagi$impact = null;
        };
    }

    @ModifyExpressionValue(method = "move", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;maybeBackOffFromEdge(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/MoverType;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 puellamagi$surfaceResponse(Vec3 motion, MoverType type, Vec3 requested) {
        return type == MoverType.SELF
                ? com.v2t.puellamagi.system.magic.魔力场.接触位移((Entity)(Object)this,motion) : motion;
    }

    @ModifyExpressionValue(method = "move", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 puellamagi$sampleImpact(Vec3 actual, MoverType type, Vec3 wanted) {
        if (type == MoverType.SELF) {
            if (puellamagi$impact != null) puellamagi$impact.accept(wanted, actual);
            丝线承载.记录位移((Entity)(Object)this,actual);
        }
        return actual;
    }
}
