// 文件路径: src/main/java/com/v2t/puellamagi/mixin/timestop/TimestopParticleEngineMixin.java

package com.v2t.puellamagi.mixin.timestop.client;

import com.v2t.puellamagi.api.access.IParticleAccess;
import com.v2t.puellamagi.api.timestop.时停;
import com.v2t.puellamagi.mixin.access.AccessParticleMixin;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.Vec3i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;


/**
 * 粒子引擎 Mixin - 时停中冻结粒子
 * 对标Roundabout 的 TimeStopParticleEngine
 */
@Mixin(ParticleEngine.class)
public class TimestopParticleEngineMixin {

    @Shadow
    protected ClientLevel level;

    //==================== 粒子添加时标记 ====================

    @ModifyVariable(method = "add(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), argsOnly = true)
    private Particle puellamagi$markParticleTS(Particle particle) {
        if (particle != null && level != null) {
            AccessParticleMixin access = (AccessParticleMixin) particle;
            Vec3i pos = new Vec3i(
                    (int) access.puellamagi$getX(),
                    (int) access.puellamagi$getY(),
                    (int) access.puellamagi$getZ()
            );

            if (((时停) level).puellamagi$inTimeStopRange(pos)) {
                ((IParticleAccess) particle).puellamagi$setTimeStopCreated(true);}
        }
        return particle;
    }

    // ==================== 粒子 Tick拦截 ====================

    @Inject(method = "tickParticle", at = @At("HEAD"), cancellable = true)
    private void puellamagi$onTickParticle(Particle particle, CallbackInfo ci) {
        if (particle instanceof ItemPickupParticle) {
            return;
        }

        AccessParticleMixin access = (AccessParticleMixin) particle;
        IParticleAccess particleAccess = (IParticleAccess) particle;

        if (access == null) {
            return;
        }

        // 时停中创建的粒子正常tick
        if (particleAccess.puellamagi$isTimeStopCreated()) {
            return;
        }

        Vec3i pos = new Vec3i(
                (int) access.puellamagi$getX(),
                (int) access.puellamagi$getY(),
                (int) access.puellamagi$getZ()
        );

        if (((时停) level).puellamagi$inTimeStopRange(pos)) {
            // 同步旧位置，防止渲染抖动
            access.puellamagi$setXO(access.puellamagi$getX());
            access.puellamagi$setYO(access.puellamagi$getY());
            access.puellamagi$setZO(access.puellamagi$getZ());
            ci.cancel();
        }
    }

    // ==================== 粒子渲染 - 固定 partialTick ====================

    // 保留 NeoForge 的粒子分层、视锥裁剪与自定义渲染类型，只调整单颗粒子的插值时间。
    @org.spongepowered.asm.mixin.injection.Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/Particle;render(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/Camera;F)V"))
    private void puellamagi$renderParticle(Particle particle, com.mojang.blaze3d.vertex.VertexConsumer vertices,
                                          Camera camera, float partialTick) {
        if (level != null && !(particle instanceof ItemPickupParticle)
                && !((时停) level).puellamagi$getTimeStoppers().isEmpty()) {
            IParticleAccess data = (IParticleAccess) particle;
            AccessParticleMixin pos = (AccessParticleMixin) particle;
            if (!data.puellamagi$isTimeStopCreated()) {
                if (((时停) level).puellamagi$inTimeStopRange(net.minecraft.core.BlockPos.containing(
                        pos.puellamagi$getX(), pos.puellamagi$getY(), pos.puellamagi$getZ()))) {
                    partialTick = data.puellamagi$getPreTSTick();
                } else {
                    data.puellamagi$setPreTSTick();
                }
            }
        }
        particle.render(vertices, camera, partialTick);
    }
}
