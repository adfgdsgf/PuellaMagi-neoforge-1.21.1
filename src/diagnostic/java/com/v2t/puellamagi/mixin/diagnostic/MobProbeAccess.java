package com.v2t.puellamagi.mixin.diagnostic;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Mob.class)
public interface MobProbeAccess {
    @Accessor("goalSelector") GoalSelector actionGoals();
    @Invoker("getAttackBoundingBox") AABB attackBounds();
}
