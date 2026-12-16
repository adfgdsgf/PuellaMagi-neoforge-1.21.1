package com.v2t.puellamagi.api.adaptation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/** 一条正在解析的适应路线的独立运行状态。 */
public record 适应路线状态(
        ResourceLocation 路线ID,
        ResourceLocation 锁定方向,
        long 本轮目标时长,
        long 本轮已用时间,
        CompoundTag 过程状态
) {
    public 适应路线状态 {
        Objects.requireNonNull(路线ID, "路线ID");
        if (本轮目标时长 < 0L || 本轮已用时间 < 0L || 本轮已用时间 > 本轮目标时长) {
            throw new IllegalArgumentException("路线时间状态无效");
        }
        过程状态 = Objects.requireNonNull(过程状态, "过程状态").copy();
    }

    @Override
    public CompoundTag 过程状态() {
        return 过程状态.copy();
    }

    public boolean 本轮时间已满() {
        return 本轮目标时长 > 0L && 本轮已用时间 >= 本轮目标时长;
    }

    public double 本轮完成比例() {
        return 本轮目标时长 <= 0L ? 0.0D : (double) 本轮已用时间 / (double) 本轮目标时长;
    }
}
