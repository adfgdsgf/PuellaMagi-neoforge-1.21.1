package com.v2t.puellamagi.system.transformation;

import com.v2t.puellamagi.api.I可变身;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.minecraft.core.HolderLookup;

/**
 * 变身能力的Capability实现
 * 附加到Player上，管理变身状态
 *
 * 注意：一个玩家只能同时拥有一个魔法少女类型
 */
public class 变身能力 implements I可变身, INBTSerializable<CompoundTag> {

    private final 变身数据 数据 = new 变身数据();

    private 变身演出.时间轴 timeline;
    private long cooldownUntil;

    public void 开始演出(变身演出.动画 motion, long now) {
        timeline = new 变身演出.时间轴(motion, now);
    }

    public long 剩余冷却(long now) {
        return Math.max(0L, cooldownUntil - now);
    }

    public void 解除(long now, int seconds) {
        重置();
        cooldownUntil = Math.max(cooldownUntil, now + seconds * 20L);
    }

    public 变身演出.时间轴 当前演出(long now) {
        return 是否已变身() && timeline != null && timeline.播放中(now) ? timeline : null;
    }

    // ==================== I可变身 实现 ====================

    @Override
    public boolean 是否已变身() {
        return 数据.是否已变身();
    }

    @Override
    public void 设置变身状态(boolean transformed) {
        数据.设置变身状态(transformed);
        if (!transformed) timeline = null;
    }

    @Override
    public ResourceLocation 获取少女类型() {
        return 数据.获取少女类型();
    }

    @Override
    public void 设置少女类型(ResourceLocation typeId) {
        数据.设置少女类型(typeId);
    }

    @Override
    public ResourceLocation 获取模型() {
        return 数据.获取模型();
    }

    @Override
    public void 设置模型(ResourceLocation modelId) {
        数据.设置模型(modelId);
    }

    @Override
    public CompoundTag 写入NBT() {
        CompoundTag tag = 数据.写入NBT();
        if (timeline != null) {
            tag.putLong("ShowStart", timeline.start());
            tag.putString("ShowMotion", timeline.motion().name());
        }
        tag.putLong("TransformCooldownUntil", cooldownUntil);
        return tag;
    }

    @Override
    public void 从NBT读取(CompoundTag tag) {
        数据.从NBT读取(tag);
        cooldownUntil = tag.getLong("TransformCooldownUntil");
        timeline = null;
        for (var motion : 变身演出.动画.values()) {
            if (motion.name().equals(tag.getString("ShowMotion")))
                timeline = new 变身演出.时间轴(motion, tag.getLong("ShowStart"));
        }
    }

    // ==================== 额外方法 ====================

    public CompoundTag 获取能力数据() {
        return 数据.获取能力数据();
    }

    public void 设置能力数据(CompoundTag data) {
        数据.设置能力数据(data);
    }

    public ResourceLocation 获取所属系列() {
        return 数据.获取所属系列();
    }

    public void 设置所属系列(ResourceLocation seriesId) {
        数据.设置所属系列(seriesId);
    }

    public int 获取当前阶段索引() {
        return 数据.获取当前阶段索引();
    }

    public void 设置当前阶段索引(int index) {
        数据.设置当前阶段索引(index);
    }

    public void 重置() {
        timeline = null;
        数据.重置();
    }

    public void 清空() {
        timeline = null;
        数据.清空();
    }

    public void 复制自(变身能力 other) {
        数据.复制自(other.数据);
        cooldownUntil = other.cooldownUntil;
        timeline = null;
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
