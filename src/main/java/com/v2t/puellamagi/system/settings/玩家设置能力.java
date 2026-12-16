// 文件路径: src/main/java/com/v2t/puellamagi/system/settings/玩家设置能力.java

package com.v2t.puellamagi.system.settings;

import com.v2t.puellamagi.api.settings.I玩家设置;
import com.v2t.puellamagi.api.settings.布尔选项;
import com.v2t.puellamagi.api.settings.玩家设置项;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.minecraft.core.HolderLookup;

import java.util.EnumMap;
import java.util.Map;

/**
 * 玩家个人设置的 Capability 实现（挂在玩家身上、人人都有）
 *
 * <h2>存储：只存"选中的选项 key"</h2>
 * 用 {@link EnumMap} 以 {@link 玩家设置项} 为键存<b>选项 key 字符串</b>。开关与下拉共用这一份存储——
 * 开关只是候选值为 关/开 的设置项（见 {@link 布尔选项}），因此
 * {@link #获取布尔}/{@link #设置布尔} 是派生视图而非第二套存储。
 *
 * <p>读取时缺失的项回落到该项默认值，所以新增设置项无需迁移旧存档。</p>
 *
 * <h2>NBT 兼容</h2>
 * 旧存档里这些项是 {@code Boolean} 标签，现在写的是 {@code String}。读取时按标签实际类型分派
 * （见 {@link #从NBT读取}），故旧档能无损升级——否则玩家的既有偏好会在更新后被静默重置。
 *
 * <h2>与队伍解耦</h2>
 * 本能力不依赖队伍。原先散在队伍系统里的个人开关（友伤/觉醒等）整体迁入本载体，
 * 独狼玩家同样拥有。跨系统查询统一走 {@link 玩家设置管理器}。
 */
public class 玩家设置能力 implements I玩家设置, INBTSerializable<CompoundTag> {

    /** 实际存储：设置项 → 选中的选项 key。未出现的项视为其默认值 */
    private final Map<玩家设置项, String> 值表 = new EnumMap<>(玩家设置项.class);


    // ==================== I玩家设置 实现 ====================

    @Override
    public String 获取选项(String key) {
        玩家设置项 项 = 玩家设置项.按key查找(key);
        if (项 == null) return null;
        return 值表.getOrDefault(项, 项.获取默认选项());
    }

    @Override
    public boolean 设置选项(String key, String 选项) {
        玩家设置项 项 = 玩家设置项.按key查找(key);
        // 校验候选值：非法选项一律拒绝，避免网络包写进无意义的值
        if (项 == null || !项.是否合法选项(选项)) return false;
        值表.put(项, 选项);
        return true;
    }

    @Override
    public boolean 获取布尔(String key) {
        return 布尔选项.转布尔(获取选项(key));
    }

    @Override
    public boolean 设置布尔(String key, boolean value) {
        return 设置选项(key, 布尔选项.由布尔(value));
    }

    @Override
    public CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        // 全写（项数少、体积可忽略），读取端按存在性回落默认值
        for (玩家设置项 项 : 玩家设置项.values()) {
            tag.putString(项.获取key(), 值表.getOrDefault(项, 项.获取默认选项()));
        }
        return tag;
    }

    @Override
    public void 从NBT读取(CompoundTag tag) {
        if (tag == null) return;
        for (玩家设置项 项 : 玩家设置项.values()) {
            String key = 项.获取key();
            if (!tag.contains(key)) continue;

            // 旧存档的布尔标签 → 转成对应选项 key（见类注释"NBT 兼容"）
            if (tag.contains(key, CompoundTag.TAG_BYTE)) {
                值表.put(项, 布尔选项.由布尔(tag.getBoolean(key)));
                continue;
            }

            String 选项 = tag.getString(key);
            // 候选值变更（如某个选项被删掉）时丢弃旧值，回落默认——不把非法值留在内存里
            if (项.是否合法选项(选项)) {
                值表.put(项, 选项);
            }
        }
    }

    // ==================== 额外方法 ====================

    /**
     * 克隆迁移：把另一份设置整体复制过来（玩家死亡/换维度时保留个人偏好）
     */
    public void 复制自(玩家设置能力 other) {
        值表.clear();
        值表.putAll(other.值表);
    }


    // ==================== INBTSerializable 实现 ====================


    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        return 写入NBT();
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag nbt) {
        从NBT读取(nbt);
    }
}
