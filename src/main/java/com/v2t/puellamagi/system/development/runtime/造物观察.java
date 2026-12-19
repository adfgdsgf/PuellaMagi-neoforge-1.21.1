package com.v2t.puellamagi.system.development.runtime;

import com.v2t.puellamagi.core.network.packets.s2c.造物显现包;
import com.v2t.puellamagi.system.development.可开发技能;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import java.util.*;

final class 造物观察 {
    private final UUID 编号;
    private final Set<ServerPlayer> 已发=new HashSet<>();
    private 造物显现包 上次;

    造物观察(UUID 编号) { this.编号=编号; }

    void 同步(ServerPlayer 来源, Set<ChunkPos> 范围, 可开发技能 技能) {
        if (范围.isEmpty() || 来源.serverLevel().players().isEmpty()) { 清空(); return; }
        var 区块=来源.serverLevel().getChunkSource().chunkMap;
        var 需发=new HashSet<ServerPlayer>();
        for (var 块:范围) 需发.addAll(区块.getPlayers(块,false));
        需发.remove(来源);
        if (!来源.isFakePlayer()) 需发.removeAll(区块.getPlayersWatching(来源));
        已发.removeIf(p -> {
            if (需发.contains(p)) return false;
            撤下(p);
            return true;
        });
        if (需发.isEmpty()) return;
        var 包=技能.远处显现(来源,编号);
        boolean 变化=!包.equals(上次);
        上次=包;
        for (var p:需发) if (已发.add(p) || 变化) 网络工具.发送给玩家(p,包);
    }

    private void 撤下(ServerPlayer p) {
        if (上次!=null && !p.hasDisconnected())
            网络工具.发送给玩家(p,造物显现包.撤下(上次.维度(),编号));
    }

    void 清空() {
        已发.forEach(this::撤下);
        已发.clear();
        上次=null;
    }
}
