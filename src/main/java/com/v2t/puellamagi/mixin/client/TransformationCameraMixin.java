package com.v2t.puellamagi.mixin.client;

import com.v2t.puellamagi.client.transformation.变身渲染;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class TransformationCameraMixin {
    @Shadow protected abstract void setRotation(float yaw,float pitch,float roll);

    @Shadow protected abstract void move(float forward,float up,float left);
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow private float getMaxZoom(float distance) { throw new AssertionError(); }

    // 先检查眼睛到构图中心的短距离，再由原版八个碰撞采样点限制向后移动的距离。
    @Inject(method="setup",at=@At("RETURN"))
    private void puellamagi$framePlayer(BlockGetter level, Entity entity, boolean detached, boolean front,
                                         float partial, CallbackInfo ci) {
        if (!detached || !front || entity!=net.minecraft.client.Minecraft.getInstance().player) return;
        var frame=变身渲染.shot(partial);
        if (frame==null) return;
        var hit=level.clip(new ClipContext(entity.getEyePosition(partial),frame.target(),
                ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,entity));
        if (hit.getType()!=HitResult.Type.MISS) return;
        Camera camera=(Camera)(Object)this;
        Vec3 original=camera.getPosition();
        float yaw=camera.getYRot(), pitch=camera.getXRot(), roll=camera.getRoll();
        setRotation(frame.yaw(),frame.pitch(),frame.roll());
        setPosition(frame.target());
        // 近景若仍固定后退四格，最小视场角会把眼部特写拉回半身景。
        float distance=getMaxZoom(frame.distance());
        if (distance<1) {
            setPosition(original);
            setRotation(yaw,pitch,roll);
            return;
        }
        move(-distance,0,0);
    }
}
