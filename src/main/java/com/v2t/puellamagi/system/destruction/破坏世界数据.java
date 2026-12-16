// 文件路径: src/main/java/com/v2t/puellamagi/system/destruction/破坏世界数据.java

package com.v2t.puellamagi.system.destruction;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 破坏世界数据——cutId 的世界级持久化发号器（单一真相）
 *
 * 为什么必须持久化（历史缺陷的根修）：
 * cutId 是"已物化"簿记的键，而"已物化"集合随实体 NBT 持久化。
 * 若发号器每会话从 1 重新计数，新会话的 cutId 会撞上旧存档中已物化的同号——
 * 所有新切割被误判"已物化"而拒绝物化。发号器随世界持久化后，cutId 跨会话永不重复。
 *
 * SavedData 模式：每个 ServerLevel 一份，随世界存盘。
 */
public class 破坏世界数据 extends SavedData {

    private static final String 文件名 = "puellamagi_destruction";
    private static final String NBT_下一cutId = "NextCutId";

    /**
     * 升级护栏基数：旧版本每会话从 1 重新计数，存档中的"已物化"存证含大量小号 cutId。
     * 本数据首次加载（无存档记录）时从该基数起发号，确保新号绝不撞上旧存档的存证号。
     * 仅此一次迁移语义，后续正常持久化递增。
     */
    private static final int 升级护栏基数 = 1_000_000;

    private int 下一cutId = 升级护栏基数;

    /** 获取（必要时加载）该世界的破坏世界数据。 */
    public static 破坏世界数据 获取(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(破坏世界数据::new, (tag, registries) -> 破坏世界数据.读取(tag)),
                文件名);
    }

    /** 发放一个新的、全局唯一的 cutId（服务端调用）。 */
    public synchronized int 发号() {
        int id = 下一cutId++;
        setDirty();
        return id;
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.putInt(NBT_下一cutId, 下一cutId);
        return tag;
    }

    private static 破坏世界数据 读取(CompoundTag tag) {
        破坏世界数据 数据 = new 破坏世界数据();
        数据.下一cutId = Math.max(1, tag.getInt(NBT_下一cutId));
        return 数据;
    }
}
