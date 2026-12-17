package com.v2t.puellamagi.api;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/** 技能只暴露已保存的可用方案编号。输入端无需理解具体方案如何布置。 */
public interface 可选方案 extends I技能 {
    List<Integer> 可用方案(Player player);
    int 当前方案(Player player);
    int 方案上限();
    void 切换方案(ServerPlayer player, int index);
}
