package com.v2t.puellamagi.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.Map;

/** 变体只改变施放参数，操作、冷却和开关状态仍属于基础技能。 */
public interface 可定制技能 extends I技能 {
    Map<ResourceLocation,String> 变体(Player p);
    ResourceLocation 当前变体(Player p);
    void 选用(ServerPlayer p,ResourceLocation id);
}
