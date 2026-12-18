package com.v2t.puellamagi.system.heartseed.meditation;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import com.v2t.puellamagi.system.heartseed.心之种物品;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 一次入静的临时状态，不跨世界、死亡或重登。 */
public final class 灵思状态 {
    private final Vec3 起点;
    private final ResourceKey<Level> 世界;
    private boolean 已提示;
    private boolean 已同调;

    public 灵思状态(ServerPlayer 玩家) {
        起点 = 玩家.position();
        世界 = 玩家.level().dimension();
    }

    boolean 仍在原地(ServerPlayer 玩家) {
        return 玩家.level().dimension() == 世界 && 起点.distanceToSqr(玩家.position()) < .01;
    }

    void 反馈(ServerPlayer 玩家) {
        boolean 稳定 = 玩家.getUseItem().getItem() instanceof 心之种物品 && 灵思.可引导(玩家)
                && 本相构建.读取(心之种成长.读取(玩家)).同调(玩家.getTicksUsingItem()) >= 1;
        if (稳定 && !已同调)
            玩家.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .8f, 1.3f);
        已同调 = 稳定;
        提示(玩家);
    }

    void 提示(ServerPlayer 玩家) {
        if (已提示 || !灵思.可引导(玩家)) return;
        已提示 = true;
        玩家.displayClientMessage(Component.translatable("heart.meditation.ready"), true);
    }
}
