// 文件路径: src/main/java/com/v2t/puellamagi/api/adaptation/适应快照.java

package com.v2t.puellamagi.api.adaptation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 适应内容读取到的只读状态。 */
public record 适应快照(
        ResourceLocation 现象ID,
        ResourceLocation 当前路线ID,
        Set<ResourceLocation> 已完成路线,
        Map<ResourceLocation, Integer> 路线完成次数,
        CompoundTag 已完成成果状态,
        CompoundTag 过程状态,
        Set<ResourceLocation> 已获得成果,
        Set<ResourceLocation> 已禁用成果,
        long 本轮目标时长,
        long 本轮已用时间,
        double 已提交最高DPS,
        double 待提交最高DPS,
        ResourceLocation 玩家方向,
        Map<ResourceLocation, 适应路线状态> 进行中路线,
        int 已完成现象轮数,
        int 当前转动等级,
        Set<ResourceLocation> 已获得方向
) {
    public 适应快照(
            ResourceLocation 现象ID,
            ResourceLocation 当前路线ID,
            Set<ResourceLocation> 已完成路线,
            Map<ResourceLocation, Integer> 路线完成次数,
            CompoundTag 已完成成果状态,
            CompoundTag 过程状态,
            Set<ResourceLocation> 已获得成果,
            Set<ResourceLocation> 已禁用成果,
            long 本轮目标时长,
            long 本轮已用时间,
            double 已提交最高DPS,
            double 待提交最高DPS,
            ResourceLocation 玩家方向) {
        this(现象ID, 当前路线ID, 已完成路线, 路线完成次数, 已完成成果状态, 过程状态,
                已获得成果, 已禁用成果, 本轮目标时长, 本轮已用时间, 已提交最高DPS,
                待提交最高DPS, 玩家方向,
                当前路线ID == null ? Map.of() : Map.of(当前路线ID,
                        new 适应路线状态(当前路线ID, 玩家方向, 本轮目标时长, 本轮已用时间, 过程状态)),
                路线完成次数.values().stream().mapToInt(Integer::intValue).max().orElse(0), 0, Set.of());
    }

    public 适应快照(
            ResourceLocation 现象ID,
            ResourceLocation 当前路线ID,
            Set<ResourceLocation> 已完成路线,
            Map<ResourceLocation, Integer> 路线完成次数,
            CompoundTag 已完成成果状态,
            CompoundTag 过程状态,
            Set<ResourceLocation> 已获得成果,
            Set<ResourceLocation> 已禁用成果,
            long 本轮目标时长,
            long 本轮已用时间,
            double 已提交最高DPS,
            double 待提交最高DPS,
            ResourceLocation 玩家方向,
            Map<ResourceLocation, 适应路线状态> 进行中路线) {
        this(现象ID, 当前路线ID, 已完成路线, 路线完成次数, 已完成成果状态, 过程状态,
                已获得成果, 已禁用成果, 本轮目标时长, 本轮已用时间, 已提交最高DPS,
                待提交最高DPS, 玩家方向, 进行中路线,
                路线完成次数.values().stream().mapToInt(Integer::intValue).max().orElse(0), 0, Set.of());
    }

    public 适应快照(
            ResourceLocation 现象ID,
            ResourceLocation 当前路线ID,
            Set<ResourceLocation> 已完成路线,
            Map<ResourceLocation, Integer> 路线完成次数,
            CompoundTag 已完成成果状态,
            CompoundTag 过程状态,
            Set<ResourceLocation> 已获得成果,
            Set<ResourceLocation> 已禁用成果,
            long 本轮目标时长,
            long 本轮已用时间,
            double 已提交最高DPS,
            double 待提交最高DPS,
            ResourceLocation 玩家方向,
            Map<ResourceLocation, 适应路线状态> 进行中路线,
            int 已完成现象轮数) {
        this(现象ID, 当前路线ID, 已完成路线, 路线完成次数, 已完成成果状态, 过程状态,
                已获得成果, 已禁用成果, 本轮目标时长, 本轮已用时间, 已提交最高DPS,
                待提交最高DPS, 玩家方向, 进行中路线, 已完成现象轮数, 0, Set.of());
    }

    public 适应快照 {
        Objects.requireNonNull(现象ID, "现象ID");
        if (已完成现象轮数 < 0) throw new IllegalArgumentException("现象完成轮数不能为负数");
        if (当前转动等级 < 0) throw new IllegalArgumentException("当前转动等级不能为负数");
        if (本轮目标时长 < 0L || 本轮已用时间 < 0L || 本轮已用时间 > 本轮目标时长) {
            throw new IllegalArgumentException("适应时间状态无效");
        }
        if (!Double.isFinite(已提交最高DPS) || 已提交最高DPS < 0.0D
                || !Double.isFinite(待提交最高DPS) || 待提交最高DPS < 已提交最高DPS) {
            throw new IllegalArgumentException("现象DPS状态无效");
        }
        已完成路线 = 只读集合(已完成路线, "已完成路线");
        路线完成次数 = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(路线完成次数, "路线完成次数")));
        已获得成果 = 只读集合(已获得成果, "已获得成果");
        已禁用成果 = 只读集合(已禁用成果, "已禁用成果");
        if (!已获得成果.containsAll(已禁用成果)) throw new IllegalArgumentException("不能禁用尚未获得的成果");
        已获得方向 = 只读集合(已获得方向, "已获得方向");
        已完成成果状态 = Objects.requireNonNull(已完成成果状态, "已完成成果状态").copy();
        过程状态 = Objects.requireNonNull(过程状态, "过程状态").copy();
        进行中路线 = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(进行中路线, "进行中路线")));
    }

    public ResourceLocation 当前路线ID() { return 当前路线ID; }
    public 适应路线状态 当前路线状态() { return 当前路线ID == null ? null : 进行中路线.get(当前路线ID); }
    @Override public CompoundTag 已完成成果状态() { return 已完成成果状态.copy(); }
    @Override public CompoundTag 过程状态() { return 过程状态.copy(); }
    public boolean 成果已启用(ResourceLocation 成果ID) { return 已获得成果.contains(成果ID) && !已禁用成果.contains(成果ID); }
    public static final String 出力设置键 = "outputPercent";

    public int 出力百分比(ResourceLocation 成果ID) {
        if (!成果已启用(成果ID)) return 0;
        var 设置 = 已完成成果状态.getCompound(出力设置键);
        return 设置.contains(成果ID.toString()) ? 设置.getInt(成果ID.toString()) : 100;
    }

    public double 实际出力(ResourceLocation 成果ID, double 进度) {
        return 进度 * (出力百分比(成果ID) / 100.0D);
    }

    public boolean 是否适应中() { return !进行中路线.isEmpty(); }
    public boolean 是否进行中(ResourceLocation 路线ID) { return 进行中路线.containsKey(路线ID); }
    public boolean 是否完成路线(ResourceLocation 路线ID) { return 完成轮数(路线ID) > 0; }
    public int 完成轮数(ResourceLocation 路线ID) { return 路线完成次数.getOrDefault(路线ID, 0); }
    public int 已完成总轮数() { return 已完成现象轮数; }
    public boolean 已获得方向(ResourceLocation 方向ID) { return 已获得方向.contains(方向ID); }
    public double 本轮完成比例() { 适应路线状态 状态 = 当前路线状态(); return 状态 == null ? 0.0D : 状态.本轮完成比例(); }
    public boolean 本轮时间已满() { 适应路线状态 状态 = 当前路线状态(); return 状态 != null && 状态.本轮时间已满(); }

    private static Set<ResourceLocation> 只读集合(Set<ResourceLocation> 集合, String 名称) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(集合, 名称)));
    }
}
