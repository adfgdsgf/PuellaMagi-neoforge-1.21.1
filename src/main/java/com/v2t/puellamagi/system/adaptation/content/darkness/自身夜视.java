package com.v2t.puellamagi.system.adaptation.content.darkness;

import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** 仅向本人提供原版夜视。药水由原版同步，适应不会改写其时长或把临时效果写入玩家存档。 */
final class 自身夜视 {
    private static final Set<ServerPlayer> 已发送 = Collections.newSetFromMap(new WeakHashMap<>());

    private 自身夜视() {}

    static void 同步(ServerPlayer 玩家) {
        if (玩家.hasEffect(MobEffects.NIGHT_VISION)) {
            已发送.remove(玩家);
        } else if (已发送.add(玩家)) {
            var 夜视 = new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION,
                    0, false, false, false);
            玩家.connection.send(new ClientboundUpdateMobEffectPacket(玩家.getId(), 夜视, false));
        }
    }

    static void 撤回(ServerPlayer 玩家) {
        if (已发送.remove(玩家) && !玩家.hasEffect(MobEffects.NIGHT_VISION)) {
            玩家.connection.send(new ClientboundRemoveMobEffectPacket(玩家.getId(), MobEffects.NIGHT_VISION));
        }
    }
}
