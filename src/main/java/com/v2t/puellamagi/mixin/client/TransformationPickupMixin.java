package com.v2t.puellamagi.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.v2t.puellamagi.client.transformation.effect.丝线拾取;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 只替换拾取通知中的视觉表现，保留原版音效、数量同步和实体移除。 */
@Mixin(ClientPacketListener.class)
public abstract class TransformationPickupMixin {
    @WrapOperation(method = "handleTakeItemEntity", at = @At(value = "NEW",
            target = "net/minecraft/client/particle/ItemPickupParticle"))
    private ItemPickupParticle puellamagi$pickup(EntityRenderDispatcher renderer, RenderBuffers buffers,
            ClientLevel level, Entity source, Entity target, Operation<ItemPickupParticle> original,
            ClientboundTakeItemEntityPacket packet) {
        if (source instanceof ItemEntity drop && target instanceof AbstractClientPlayer player
                && player.getId() == packet.getPlayerId()) {
            var effect = 丝线拾取.create(renderer, buffers, level, drop, player, packet.getAmount());
            if (effect != null) return effect;
        }
        return original.call(renderer, buffers, level, source, target);
    }
}
