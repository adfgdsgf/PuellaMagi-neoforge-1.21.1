package com.v2t.puellamagi.system.resource;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** 仅在变更已经提交、资源从有余量变为耗尽时发布。监听方在自己的安全更新点处理。 */
public final class 资源耗尽事件 extends Event {
    public final ServerPlayer 玩家;
    public final ResourceLocation 资源;

    public 资源耗尽事件(ServerPlayer player, ResourceLocation id) {
        玩家=player;
        资源=id;
    }
}
