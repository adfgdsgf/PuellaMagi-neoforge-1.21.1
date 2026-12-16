// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/灾厄洗牌袋世界数据.java

package com.v2t.puellamagi.system.ability.calamity;

import com.v2t.puellamagi.core.data.ModWorldData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 灾厄洗牌袋的全局持久化存储（不放回抽样的"已用记录"）
 *
 * <h2>存什么</h2>
 * 每个被标记目标一个"袋子"：记录它<b>已经发作过哪些灾厄</b>（按灾厄 ID）。
 * 结构：目标UUID → 已用灾厄ID集合。
 *
 * <h2>为什么要持久化</h2>
 * 洗牌进度应跨重启保留——否则重启就把"快抽空的袋子"清零，玩家会突然连续吃到重复灾厄。
 * 故仿 {@link 灾厄标记世界数据} 落进存档 {@code save/data/puellamagi_calamity_bag.dat}。
 *
 * <h2>职责边界（高内聚低耦合）</h2>
 * 本类<b>仅是数据容器 + 持久化</b>，不含任何"抽哪个/何时重置"的业务逻辑——那些在
 * {@link 灾厄洗牌袋}（算法）里。本类只提供"读袋/记一笔/移除若干/清空袋子"的原子操作。
 */
public class 灾厄洗牌袋世界数据 extends ModWorldData {

    private static final String DATA_ID = "puellamagi_calamity_bag";

    // NBT 键名
    private static final String KEY_目标列表 = "Targets";
    private static final String KEY_目标UUID = "TargetUUID";
    private static final String KEY_已用列表 = "UsedIds";

    /** 目标UUID → 已发作过的灾厄ID集合 */
    private final Map<UUID, Set<ResourceLocation>> 已用表 = new HashMap<>();

    // ==================== 获取入口 ====================

    public static 灾厄洗牌袋世界数据 获取(MinecraftServer server) {
        return 获取数据(server, DATA_ID, 灾厄洗牌袋世界数据::new, tag -> {
            灾厄洗牌袋世界数据 data = new 灾厄洗牌袋世界数据();
            data.从NBT加载(tag);
            return data;
        });
    }

    // ==================== 数据访问（供洗牌袋算法调用） ====================

    /**
     * 获取某目标已用的灾厄ID集合（只读副本；不存在返回空集）
     *
     * <p>返回副本而非内部引用，避免调用方误改内部状态——结构性修改一律走下面的方法。</p>
     */
    public Set<ResourceLocation> 获取已用(UUID 目标UUID) {
        Set<ResourceLocation> 集 = 已用表.get(目标UUID);
        return 集 == null ? new HashSet<>() : new HashSet<>(集);
    }

    /**
     * 记一笔：把某灾厄标记为"该目标已发作过"
     */
    public void 记录已用(UUID 目标UUID, ResourceLocation 灾厄ID) {
        已用表.computeIfAbsent(目标UUID, k -> new HashSet<>()).add(灾厄ID);
        标记已修改();
    }

    /**
     * 从某目标的袋子里移除一批灾厄ID（做法②重置：只清"当前候选池"那部分，别档进度保留）
     *
     * @param 目标UUID  目标
     * @param 待移除   要从已用记录里去掉的灾厄ID集合
     */
    public void 移除若干(UUID 目标UUID, Set<ResourceLocation> 待移除) {
        Set<ResourceLocation> 集 = 已用表.get(目标UUID);
        if (集 == null || 待移除 == null || 待移除.isEmpty()) return;
        if (集.removeAll(待移除)) {
            if (集.isEmpty()) 已用表.remove(目标UUID);
            标记已修改();
        }
    }

    /**
     * 清空某目标的整个袋子（目标标记被全部清除时联动调用 → 实现"取消标记再重上=重置"）
     *
     * @return 是否确实清掉了一个非空袋子
     */
    public boolean 清空袋子(UUID 目标UUID) {
        boolean 移除了 = 已用表.remove(目标UUID) != null;
        if (移除了) 标记已修改();
        return 移除了;
    }

    // ==================== 序列化 ====================

    @Override
    protected void 从NBT加载(CompoundTag tag) {
        已用表.clear();

        ListTag 目标列表 = tag.getList(KEY_目标列表, Tag.TAG_COMPOUND);
        for (int i = 0; i < 目标列表.size(); i++) {
            CompoundTag 目标项 = 目标列表.getCompound(i);
            UUID 目标UUID = 目标项.getUUID(KEY_目标UUID);

            Set<ResourceLocation> 集 = new HashSet<>();
            ListTag idList = 目标项.getList(KEY_已用列表, Tag.TAG_STRING);
            for (int j = 0; j < idList.size(); j++) {
                ResourceLocation id = ResourceLocation.tryParse(idList.getString(j));
                if (id != null) 集.add(id);
            }
            if (!集.isEmpty()) {
                已用表.put(目标UUID, 集);
            }
        }
    }

    @Override
    protected CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();

        ListTag 目标列表 = new ListTag();
        for (Map.Entry<UUID, Set<ResourceLocation>> 目标项 : 已用表.entrySet()) {
            CompoundTag 目标Tag = new CompoundTag();
            目标Tag.putUUID(KEY_目标UUID, 目标项.getKey());

            ListTag idList = new ListTag();
            for (ResourceLocation id : 目标项.getValue()) {
                idList.add(StringTag.valueOf(id.toString()));
            }
            目标Tag.put(KEY_已用列表, idList);
            目标列表.add(目标Tag);
        }
        tag.put(KEY_目标列表, 目标列表);

        return tag;
    }
}
