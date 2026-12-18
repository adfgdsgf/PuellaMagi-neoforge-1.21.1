package com.v2t.puellamagi.mixin.client;

import com.v2t.puellamagi.client.animation.视线交接;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class EyeCameraMixin {
    @Shadow protected abstract void setRotation(float yaw,float pitch,float roll);
    @Shadow protected abstract void setPosition(Vec3 position);

    // 在原版计算第一/第三人称取景与碰撞前，仅替换眼位及朝向。
    @Inject(method="setup",at=@At(value="INVOKE",target="Lnet/minecraft/client/Camera;setPosition(DDD)V",shift=At.Shift.AFTER))
    private void puellamagi$eye(BlockGetter level, Entity entity, boolean third, boolean front,
                                float partial, CallbackInfo ci) {
        var frame=视线交接.取景(partial);
        if (frame==null) {
            if (entity==net.minecraft.client.Minecraft.getInstance().player && entity instanceof net.minecraft.world.entity.LivingEntity living) {
                var delta=com.v2t.puellamagi.client.destruction.身体落地.眼位变化(living,partial);
                if (delta.lengthSqr()>0) setPosition(((Camera)(Object)this).getPosition().add(delta));
            }
            return;
        }
        setRotation(frame.偏航(),frame.俯仰(),frame.横滚());
        setPosition(frame.位置());
    }
}
