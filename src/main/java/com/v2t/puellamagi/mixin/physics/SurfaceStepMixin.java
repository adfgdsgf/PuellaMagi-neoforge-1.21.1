package com.v2t.puellamagi.mixin.physics;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.v2t.puellamagi.foundation.geometry.球形表面;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 原版尝试第一个能改善横移的高度。连续曲面的内部采样层不能当成一级级台阶。 */
@Mixin(Entity.class)
abstract class SurfaceStepMixin {
    @WrapOperation(method="collectCandidateStepUpHeights",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/phys/shapes/VoxelShape;getCoords(Lnet/minecraft/core/Direction$Axis;)Lit/unimi/dsi/fastutil/doubles/DoubleList;"))
    private static DoubleList puellamagi$steps(VoxelShape shape,Direction.Axis axis,Operation<DoubleList> original) {
        return shape instanceof 球形表面 surface && axis==Direction.Axis.Y
                ? surface.台阶高度() : original.call(shape,axis);
    }
}
