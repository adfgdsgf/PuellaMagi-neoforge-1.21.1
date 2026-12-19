package com.v2t.puellamagi.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.Map;

/** 变体只改变施放参数，操作、冷却和开关状态仍属于基础技能。 */
public interface 可定制技能 extends I技能 {
    Map<ResourceLocation,String> 变体(Player p);
    ResourceLocation 当前变体(Player p);
    default Component 变体描述(Player p, ResourceLocation id, Component 槽位) { return 获取描述(槽位); }
    default boolean 基础跟随选用() { return false; }
    default boolean 可选用(ServerPlayer p, ResourceLocation id) { return 可以使用(p); }
    void 选用(ServerPlayer p,ResourceLocation id);
}
