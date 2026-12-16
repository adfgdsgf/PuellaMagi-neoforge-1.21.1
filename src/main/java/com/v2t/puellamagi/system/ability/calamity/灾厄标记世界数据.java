// 文件路径: src/main/java/com/v2t/puellamagi/system/calamity/灾厄标记世界数据.java

package com.v2t.puellamagi.system.ability.calamity;

import com.v2t.puellamagi.core.data.ModWorldData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 灾厄标记的全局持久化存储
 *
 * 存储结构：目标UUID → {来源使用者UUID → 灾厄标记}
 * 支持"一个目标被多个使用者同时标记"（调度时各自按距离算强度，取最强发作）。
 *
 * 仅作纯数据容器 + 持久化，对外的增删查语义封装在 灾厄标记管理器。
 * 存储位置：save/data/puellamagi_calamity.dat
 */
public class 灾厄标记世界数据 extends ModWorldData {

    private static final String DATA_ID = "puellamagi_calamity";

    // NBT 键名
    private static final String KEY_目标列表 = "Targets";
    private static final String KEY_目标UUID = "TargetUUID";
    private static final String KEY_标记列表 = "Marks";

    /** 目标UUID → (来源UUID → 标记) */
    private final Map<UUID, Map<UUID, 灾厄标记>> 标记表 = new HashMap<>();

    // ==================== 获取入口 ====================

    public static 灾厄标记世界数据 获取(MinecraftServer server) {
        return 获取数据(server, DATA_ID, 灾厄标记世界数据::new, tag -> {
            灾厄标记世界数据 data = new 灾厄标记世界数据();
            data.从NBT加载(tag);
            return data;
        });
    }

    // ==================== 数据访问（供管理器调用） ====================

    /**
     * 获取标记表（只读语义，调用方不应直接结构性修改，请走管理器）
     */
    public Map<UUID, Map<UUID, 灾厄标记>> 获取标记表() {
        return 标记表;
    }

    /**
     * 添加/覆盖一条标记
     */
    public void 放入标记(UUID 目标UUID, 灾厄标记 标记) {
        标记表.computeIfAbsent(目标UUID, k -> new HashMap<>())
                .put(标记.获取来源使用者UUID(), 标记);
        标记已修改();
    }

    /**
     * 移除某目标被某来源打的标记；若该目标已无任何标记则清理空表
     *
     * @return 是否确实移除了一条标记
     */
    public boolean 移除标记(UUID 目标UUID, UUID 来源UUID) {
        Map<UUID, 灾厄标记> 来源表 = 标记表.get(目标UUID);
        if (来源表 == null) return false;

        boolean 移除了 = 来源表.remove(来源UUID) != null;
        if (来源表.isEmpty()) {
            标记表.remove(目标UUID);
        }
        if (移除了) 标记已修改();
        return 移除了;
    }

    /**
     * 移除某目标的全部标记（如目标死亡）
     */
    public boolean 移除目标全部标记(UUID 目标UUID) {
        boolean 移除了 = 标记表.remove(目标UUID) != null;
        if (移除了) 标记已修改();
        return 移除了;
    }

    /**
     * 获取某目标的全部标记（来源 → 标记），不存在返回 null
     */
    public Map<UUID, 灾厄标记> 获取目标标记(UUID 目标UUID) {
        return 标记表.get(目标UUID);
    }

    public boolean 是否被标记(UUID 目标UUID) {
        Map<UUID, 灾厄标记> 来源表 = 标记表.get(目标UUID);
        return 来源表 != null && !来源表.isEmpty();
    }

    // ==================== 序列化 ====================

    @Override
    protected void 从NBT加载(CompoundTag tag) {
        标记表.clear();

        ListTag 目标列表 = tag.getList(KEY_目标列表, Tag.TAG_COMPOUND);
        for (int i = 0; i < 目标列表.size(); i++) {
            CompoundTag 目标项 = 目标列表.getCompound(i);
            UUID 目标UUID = 目标项.getUUID(KEY_目标UUID);

            Map<UUID, 灾厄标记> 来源表 = new HashMap<>();
            ListTag 标记列表 = 目标项.getList(KEY_标记列表, Tag.TAG_COMPOUND);
            for (int j = 0; j < 标记列表.size(); j++) {
                灾厄标记 标记 = 灾厄标记.从NBT读取(标记列表.getCompound(j));
                来源表.put(标记.获取来源使用者UUID(), 标记);
            }
            if (!来源表.isEmpty()) {
                标记表.put(目标UUID, 来源表);
            }
        }
    }

    @Override
    protected CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();

        ListTag 目标列表 = new ListTag();
        for (Map.Entry<UUID, Map<UUID, 灾厄标记>> 目标项 : 标记表.entrySet()) {
            CompoundTag 目标Tag = new CompoundTag();
            目标Tag.putUUID(KEY_目标UUID, 目标项.getKey());

            ListTag 标记列表 = new ListTag();
            for (灾厄标记 标记 : 目标项.getValue().values()) {
                标记列表.add(标记.写入NBT());
            }
            目标Tag.put(KEY_标记列表, 标记列表);
            目标列表.add(目标Tag);
        }
        tag.put(KEY_目标列表, 目标列表);

        return tag;
    }
}
