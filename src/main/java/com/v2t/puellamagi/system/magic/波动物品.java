package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.foundation.magic.波动采样;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;

/** 物品自行校验其来源。只有附近存在接收者时才读取落在世界中的物品。 */
public interface 波动物品 {
    void 发出波动(ServerLevel 世界, ItemEntity 掉落, 波动采样 接收);
}
