package com.v2t.puellamagi.mixin.destruction;

import com.v2t.puellamagi.system.destruction.身体死亡;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(LivingEntity.class)
abstract class DeathTrackingMixin {
    @ModifyConstant(method="tickDeath",constant=@Constant(intValue=20))
    private int puellamagi$trackingTime(int vanilla) {
        return 身体死亡.移除时刻((LivingEntity)(Object)this,vanilla);
    }
}
