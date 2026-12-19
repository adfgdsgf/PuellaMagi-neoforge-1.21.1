package com.v2t.puellamagi.system.development.runtime;

import com.mojang.authlib.GameProfile;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.util.FakePlayer;
import java.util.UUID;

/** 仅为现有物理接口提供世界和归属，不加入玩家名册，不加载玩家背包或契约。 */
final class 环境载体 extends FakePlayer {
    环境载体(ServerLevel 世界, UUID 归属, ChunkPos 块, 魔力底色 色) {
        super(世界,new GameProfile(归属,"[Construct]"));
        setPos(块.getMiddleBlockX(),世界.getSeaLevel(),块.getMiddleBlockZ());
        setData(模组附件.个人魔力色,色);
    }
}
