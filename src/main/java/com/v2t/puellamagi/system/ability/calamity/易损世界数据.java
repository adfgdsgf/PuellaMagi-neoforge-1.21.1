// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/易损世界数据.java

package com.v2t.puellamagi.system.ability.calamity;

import com.v2t.puellamagi.core.data.ModWorldData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 易损值的全局持久化存储
 *
 * <h2>存什么</h2>
 * 两份同生共死的数据：
 * <ul>
 *     <li><b>易损表</b>：目标UUID → 当前易损倍率。随时间累积/衰减的脆弱倍率（详见 {@link 易损管理器}），
 *         不走原版 MobEffect，独立持久化。</li>
 *     <li><b>曾标记者表</b>：目标UUID → 曾标记过该目标的使用者UUID集合。用于"易损放大"判定——
 *         <b>只要在该目标这身易损消退完之前标记过它的使用者（及其下属），打它都享受放大</b>，
 *         即使现在已取消标记。等易损退到最低被移除，这份资格随之清空。</li>
 * </ul>
 *
 * <h2>为什么和标记分开存</h2>
 * 易损的生命周期与标记<b>不一致</b>：标记被清除后，易损要"逐渐降到最低"而非立即消失，
 * 因此会存在"已无标记、但易损值仍 > 最低"的目标。这些目标已不在标记表里，调度器扫不到，
 * 故易损必须有自己的一份数据与遍历，才能继续驱动它们衰减。"曾标记者"伴随易损同期存在，
 * 正是为了在这段"无标记但仍脆弱"的衰退期里，认得出谁有资格享受放大。
 *
 * 仅作纯数据容器 + 持久化，对外增删查语义封装在 {@link 易损管理器}。
 * 存储位置：save/data/puellamagi_fragility.dat
 */
public class 易损世界数据 extends ModWorldData {

    private static final String DATA_ID = "puellamagi_fragility";

    // NBT 键名
    private static final String KEY_条目列表 = "Entries";
    private static final String KEY_目标UUID = "TargetUUID";
    private static final String KEY_易损值 = "Value";
    private static final String KEY_曾标记者 = "PastMarkers";

    /** 目标UUID → 当前易损倍率 */
    private final Map<UUID, Float> 易损表 = new HashMap<>();

    /** 目标UUID → 曾标记过它的使用者UUID集合（与易损值同生共死，退完即清） */
    private final Map<UUID, Set<UUID>> 曾标记者表 = new HashMap<>();

    // ==================== 获取入口 ====================

    public static 易损世界数据 获取(MinecraftServer server) {
        return 获取数据(server, DATA_ID, 易损世界数据::new, tag -> {
            易损世界数据 data = new 易损世界数据();
            data.从NBT加载(tag);
            return data;
        });
    }

    // ==================== 数据访问（供管理器调用） ====================

    /**
     * 获取易损表（供管理器遍历/读写）
     */
    public Map<UUID, Float> 获取易损表() {
        return 易损表;
    }

    /**
     * 读取某目标的易损值；无记录返回 0（由管理器换算成默认最低倍率）
     */
    public float 获取易损值(UUID 目标UUID) {
        Float 值 = 易损表.get(目标UUID);
        return 值 == null ? 0f : 值;
    }

    /**
     * 设置某目标的易损值
     */
    public void 设置易损值(UUID 目标UUID, float 值) {
        易损表.put(目标UUID, 值);
        标记已修改();
    }

    /**
     * 移除某目标的易损记录（衰减到最低时调用，避免表无限增长）
     *
     * <p>易损资格的总清算点：易损值与曾标记者集合<b>一起</b>清除——这身脆弱彻底消退，
     * 曾标记者享受放大的资格也随之归零。二者同生共死。</p>
     */
    public void 移除(UUID 目标UUID) {
        boolean 改了 = 易损表.remove(目标UUID) != null;
        改了 |= 曾标记者表.remove(目标UUID) != null;
        if (改了) {
            标记已修改();
        }
    }

    public boolean 含有(UUID 目标UUID) {
        return 易损表.containsKey(目标UUID);
    }

    // ==================== 曾标记者（放大资格） ====================

    /**
     * 登记一名"曾标记过该目标"的使用者（打标记时调用）
     *
     * <p>用 Set 去重：同一使用者反复标记/重标，只记一次。资格持续到该目标易损退完被 {@link #移除}。</p>
     */
    public void 记录曾标记者(UUID 目标UUID, UUID 使用者UUID) {
        if (目标UUID == null || 使用者UUID == null) return;
        曾标记者表.computeIfAbsent(目标UUID, k -> new HashSet<>()).add(使用者UUID);
        标记已修改();
    }

    /**
     * 查询某使用者是否在该目标的"曾标记者"名单里（即是否有资格享受易损放大）
     */
    public boolean 是否曾标记(UUID 目标UUID, UUID 使用者UUID) {
        if (目标UUID == null || 使用者UUID == null) return false;
        Set<UUID> 集 = 曾标记者表.get(目标UUID);
        return 集 != null && 集.contains(使用者UUID);
    }

    /**
     * 获取某目标的曾标记者集合（只读副本；无则空集）
     */
    public Set<UUID> 获取曾标记者(UUID 目标UUID) {
        Set<UUID> 集 = 曾标记者表.get(目标UUID);
        return 集 == null ? Collections.emptySet() : Collections.unmodifiableSet(集);
    }

    // ==================== 序列化 ====================

    @Override
    protected void 从NBT加载(CompoundTag tag) {
        易损表.clear();
        曾标记者表.clear();
        ListTag 列表 = tag.getList(KEY_条目列表, Tag.TAG_COMPOUND);
        for (int i = 0; i < 列表.size(); i++) {
            CompoundTag 条目 = 列表.getCompound(i);
            UUID 目标UUID = 条目.getUUID(KEY_目标UUID);
            float 值 = 条目.getFloat(KEY_易损值);
            易损表.put(目标UUID, 值);

            // 曾标记者集合（旧存档无此键时为空，行为退化为"取消即不可放大"，安全兼容）
            ListTag 标记者列表 = 条目.getList(KEY_曾标记者, Tag.TAG_INT_ARRAY);
            if (!标记者列表.isEmpty()) {
                Set<UUID> 集 = new HashSet<>();
                for (int j = 0; j < 标记者列表.size(); j++) {
                    集.add(net.minecraft.nbt.NbtUtils.loadUUID(标记者列表.get(j)));
                }
                曾标记者表.put(目标UUID, 集);
            }
        }
    }

    @Override
    protected CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        ListTag 列表 = new ListTag();
        for (Map.Entry<UUID, Float> e : 易损表.entrySet()) {
            UUID 目标UUID = e.getKey();
            CompoundTag 条目 = new CompoundTag();
            条目.putUUID(KEY_目标UUID, 目标UUID);
            条目.putFloat(KEY_易损值, e.getValue());

            Set<UUID> 集 = 曾标记者表.get(目标UUID);
            if (集 != null && !集.isEmpty()) {
                ListTag 标记者列表 = new ListTag();
                for (UUID 使用者 : 集) {
                    标记者列表.add(net.minecraft.nbt.NbtUtils.createUUID(使用者));
                }
                条目.put(KEY_曾标记者, 标记者列表);
            }
            列表.add(条目);
        }
        tag.put(KEY_条目列表, 列表);
        return tag;
    }
}
