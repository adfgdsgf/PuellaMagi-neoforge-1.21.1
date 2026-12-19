package com.v2t.puellamagi.mixin.physics;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.v2t.puellamagi.system.magic.魔力表面;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import java.util.List;

@Mixin(EntityGetter.class)
public interface ManaCollisionMixin {
    @ModifyReturnValue(method="getEntityCollisions",at=@At("RETURN"))
    default List<VoxelShape> puellamagi$colliders(List<VoxelShape> original, Entity entity, AABB bounds) {
        return this instanceof Level level ? 魔力表面.合并(level,entity,bounds,original) : original;
    }
}
