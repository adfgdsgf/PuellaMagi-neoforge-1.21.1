package com.v2t.puellamagi.mixin.diagnostic;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.v2t.puellamagi.diagnostic.ActionTrace;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WrappedGoal.class)
abstract class GoalTraceMixin {
    @WrapOperation(method="tick", at=@At(value="INVOKE", target="Lnet/minecraft/world/entity/ai/goal/Goal;tick()V"))
    private void traceGoal(Goal goal, Operation<Void> original) {
        ActionTrace.during(goal, () -> original.call(goal));
    }
}
