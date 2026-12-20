package com.v2t.puellamagi.system.skill;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.minecraft.core.HolderLookup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 技能能力- Capability实现
 * 存储玩家的技能预设和冷却数据
 */
public class 技能能力 implements INBTSerializable<CompoundTag> {

    private static final String KEY_PRESETS = "Presets";
    private static final String KEY_CURRENT_INDEX = "CurrentIndex";
    private static final String KEY_COOLDOWNS = "Cooldowns";
    private static final String KEY_CD_REMAINING = "Left";
    private static final String KEY_CD_TOTAL = "Total";

    // 预设列表（无上限）
    private List<技能预设> 预设列表 = new ArrayList<>();

    // 当前激活的预设索引
    private int 当前预设索引 = 0;

    // 技能冷却表：技能ID -> 本次冷却（剩余 + 总长）
    private Map<ResourceLocation, 冷却条目> 冷却表 = new HashMap<>();


    public 技能能力() {
        // 创建默认预设
        预设列表.add(new 技能预设("预设1"));
    }

    // ==================== 预设管理 ====================

    /**
     * 获取当前预设
     */
    public 技能预设 获取当前预设() {
        if (预设列表.isEmpty()) {
            预设列表.add(new 技能预设("预设1"));
        }
        if (当前预设索引 < 0|| 当前预设索引>= 预设列表.size()) {
            当前预设索引 = 0;
        }
        return 预设列表.get(当前预设索引);
    }

    /**
     * 获取所有预设
     */
    /**
     * 获取所有预设（只读视图）
     * 外部不可直接修改列表结构，需通过添加预设/删除预设方法操作
     */
    public List<技能预设> 获取所有预设() {
        return Collections.unmodifiableList(预设列表);
    }

    /**
     * 获取当前预设索引
     */
    public int 获取当前预设索引() {
        return 当前预设索引;
    }

    /**
     * 获取预设数量
     */
    public int 获取预设数量() {
        return 预设列表.size();
    }

    /**
     * 切换到下一个预设（循环）
     */
    public void 下一个预设() {
        if (预设列表.isEmpty()) return;
        当前预设索引 = (当前预设索引 + 1) % 预设列表.size();
    }

    /**
     * 切换到上一个预设（循环）
     */
    public void 上一个预设() {
        if (预设列表.isEmpty()) return;
        当前预设索引 = (当前预设索引 - 1 + 预设列表.size()) % 预设列表.size();
    }

    /**
     * 直接切换到指定索引
     */
    public void 切换预设(int index) {
        if (index >= 0 && index < 预设列表.size()) {
            当前预设索引 = index;
        }
    }

    /**
     * 添加新预设
     */
    public void 添加预设(技能预设 preset) {
        if (preset != null) {
            预设列表.add(preset);
        }
    }

    /**
     * 重置所有预设（清空并恢复为单个默认预设）
     * 用于解除契约时清空技能配置
     */
    public void 重置所有预设() {
        预设列表.clear();
        预设列表.add(new 技能预设("预设1"));
        当前预设索引 = 0;
    }

    /**
     * 添加新的默认预设
     */
    public void 添加默认预设() {
        String name = "预设" + (预设列表.size() + 1);
        预设列表.add(new 技能预设(name));
    }

    /**
     * 删除预设
     */
    public boolean 删除预设(int index) {
        // 至少保留一个预设
        if (预设列表.size() <= 1) return false;
        if (index < 0 || index >= 预设列表.size()) return false;

        预设列表.remove(index);

        // 调整当前索引
        if (当前预设索引 >=预设列表.size()) {
            当前预设索引 = 预设列表.size() - 1;
        }
        return true;
    }

    // ==================== 冷却管理 ====================

    /**
     * 一次冷却的完整描述：<b>还剩多少</b> + <b>这一次本来有多长</b>。
     *
     * <h3>为什么必须记住"总长"</h3>
     * 冷却环／遮罩要画的是<b>进度</b>，即 {@code 剩余 / 总长}。若只存剩余量，
     * 分母就只能去问技能类型要一个<b>固定值</b>——而这对"同一个技能、不同情况下
     * CD 长度不同"的技能（力场护盾：完好时收手 1 秒，被打爆 10 秒）根本不成立：
     * 用固定分母去除一个更大的剩余量，进度会算出大于 1，遮罩条直接溢出成一长条。
     *
     * <p>把总长与剩余量存在<b>同一个条目</b>里，"这一次冷却"就成了自洽的事实：
     * 谁写入的谁决定长度，读的人不必再去别处猜分母，两边永远不会分叉。</p>
     */
    public record 冷却条目(int 剩余, int 总长) {
        public static final 冷却条目 就绪=new 冷却条目(0,0);

        public float 比例() {return 总长<=0?0:Math.clamp((float)剩余/总长,0,1);}
        public float 秒数() {return (float)剩余/net.minecraft.SharedConstants.TICKS_PER_SECOND;}

        public 冷却条目 递减一tick() {
            return new 冷却条目(剩余 - 1, 总长);
        }
    }

    /**
     * 设置技能冷却。
     *
     * <p>本次冷却的<b>总长同时被记下</b>（= ticks），供进度显示当分母。
     * 故同一技能每次可以写入不同的长度，显示始终正确。</p>
     *
     * @param skillId 技能ID
     * @param ticks 冷却tick数
     */
    public void 设置冷却(ResourceLocation skillId, int ticks) {
        if (skillId != null && ticks > 0) {
            冷却表.put(skillId, new 冷却条目(ticks, ticks));
        }
    }

    /**
     * 获取技能剩余冷却
     * @return剩余tick数，0表示可用
     */
    public int 获取剩余冷却(ResourceLocation skillId) {
        return 获取冷却(skillId).剩余();
    }

    public 冷却条目 获取冷却(ResourceLocation skillId) {
        return 冷却表.getOrDefault(skillId,冷却条目.就绪);
    }

    /**
     * 获取"这一次冷却"的总长（tick）；不在冷却中返回 0。
     *
     * <p>显示层用它作分母算进度，故它必须是<b>写入时那一刻</b>的长度，
     * 而不是技能类型的标称值——两者对动态 CD 的技能并不相等。</p>
     */
    public int 获取冷却总长(ResourceLocation skillId) {
        return 获取冷却(skillId).总长();
    }

    /**
     * 检查技能是否在冷却中
     */
    public boolean 是否冷却中(ResourceLocation skillId) {
        return 获取剩余冷却(skillId) > 0;
    }

    /**
     * 每tick更新冷却
     *
     * <p>这里是冷却递减的<b>唯一去处</b>：任何系统想让自己的技能进冷却，
     * 都只写入本表、由本方法统一推进。系统各自再维护一份计数器会导致
     * 同一次冷却被减两遍，实际时长减半。</p>
     */
    public void tick() {
        if (冷却表.isEmpty()) return;

        // 减少所有冷却并移除已结束的
        冷却表.entrySet().removeIf(entry -> {
            冷却条目 下一帧 = entry.getValue().递减一tick();
            if (下一帧.剩余() <= 0) {
                return true; // 移除
            }
            entry.setValue(下一帧);
            return false;
        });
    }

    /**
     * 清除所有冷却
     */
    public boolean 清除所有冷却() {
        if (冷却表.isEmpty()) return false;
        冷却表.clear();
        return true;
    }

    // ==================== 序列化 ====================

    public CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();

        // 保存预设列表
        ListTag presetsTag = new ListTag();
        for (技能预设 preset : 预设列表) {
            presetsTag.add(preset.写入NBT());
        }
        tag.put(KEY_PRESETS, presetsTag);

        // 保存当前索引
        tag.putInt(KEY_CURRENT_INDEX, 当前预设索引);

        // 保存冷却表（每项是"剩余 + 总长"的复合标签）
        CompoundTag cooldownsTag = new CompoundTag();
        for (Map.Entry<ResourceLocation, 冷却条目> entry : 冷却表.entrySet()) {
            CompoundTag 条目Tag = new CompoundTag();
            条目Tag.putInt(KEY_CD_REMAINING, entry.getValue().剩余());
            条目Tag.putInt(KEY_CD_TOTAL, entry.getValue().总长());
            cooldownsTag.put(entry.getKey().toString(), 条目Tag);
        }
        tag.put(KEY_COOLDOWNS, cooldownsTag);

        return tag;
    }

    public void 从NBT读取(CompoundTag tag) {
        // 读取预设列表
        预设列表.clear();
        ListTag presetsTag = tag.getList(KEY_PRESETS, Tag.TAG_COMPOUND);
        for (int i = 0; i < presetsTag.size(); i++) {
            预设列表.add(技能预设.从NBT读取(presetsTag.getCompound(i)));
        }

        // 确保至少有一个预设
        if (预设列表.isEmpty()) {
            预设列表.add(new 技能预设("预设1"));
        }

        // 读取当前索引
        当前预设索引 = tag.getInt(KEY_CURRENT_INDEX);
        if (当前预设索引 < 0 || 当前预设索引 >= 预设列表.size()) {
            当前预设索引 = 0;
        }

        // 读取冷却表
        冷却表.clear();
        CompoundTag cooldownsTag = tag.getCompound(KEY_COOLDOWNS);
        for (String key : cooldownsTag.getAllKeys()) {
            ResourceLocation id = ResourceLocation.parse(key);
            if (cooldownsTag.contains(key, Tag.TAG_COMPOUND)) {
                CompoundTag 条目Tag = cooldownsTag.getCompound(key);
                int 剩余 = 条目Tag.getInt(KEY_CD_REMAINING);
                // 旧数据/异常值兜底：总长至少不小于剩余，否则进度会算出 >1
                int 总长 = Math.max(条目Tag.getInt(KEY_CD_TOTAL), 剩余);
                if (剩余 > 0) {
                    冷却表.put(id, new 冷却条目(剩余, 总长));
                }
            } else {
                // 兼容旧存档：那时只存了一个 int（剩余量），把它同时当作总长——
                // 这一次冷却的进度条会从满格开始走，是唯一可得的合理近似。
                int 剩余 = cooldownsTag.getInt(key);
                if (剩余 > 0) {
                    冷却表.put(id, new 冷却条目(剩余, 剩余));
                }
            }
        }
    }

    // ==================== 复制 ====================

    public void 复制自(技能能力 other) {
        this.从NBT读取(other.写入NBT());
    }

    // ==================== INBTSerializable ====================


    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        return 写入NBT();
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag nbt) {
        从NBT读取(nbt);
    }

}
