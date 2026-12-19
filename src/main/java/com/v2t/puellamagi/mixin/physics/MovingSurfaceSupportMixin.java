package com.v2t.puellamagi.mixin.physics;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.v2t.puellamagi.system.magic.魔力表面;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 原版此处只遍历方块状态。补充检查真实落脚面，保持其余空中移动检查。 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class MovingSurfaceSupportMixin {
    @ModifyReturnValue(method="noBlocksAround",at=@At("RETURN"))
    private boolean puellamagi$noSupport(boolean empty,Entity entity) {
        return empty && !魔力表面.脚下有支撑(entity);
    }
}
