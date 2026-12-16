// 文件路径: src/main/java/com/v2t/puellamagi/api/adaptation/适应推进结果.java

package com.v2t.puellamagi.api.adaptation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * 内容模块对一次遭遇或一次持续解析给出的完整推进结果。
 *
 * 进度只用时间表达
 * "这轮要多久"由 {@link #本轮目标时长()} 给出，"这次直接推进多少"由
 * {@link #本轮时间增量()} 给出。再次遭遇同类现象因此表现为额外推掉一段时间，
 * 与时间自然流逝走的是同一个量，不会出现"进度满了但时间没到"这种自相矛盾的状态。
 *
 * 两个状态标签都是替换后的完整状态，不是增量；其字段含义由内容模块自己决定。
 */
public record 适应推进结果(
        ResourceLocation 路线ID,
        boolean 路线完成,
        CompoundTag 已完成成果状态,
        CompoundTag 过程状态,
        Set<ResourceLocation> 新增成果,
        long 本轮目标时长,
        long 本轮时间增量
) {

    public 适应推进结果 {
        Objects.requireNonNull(路线ID, "路线ID");
        if (本轮目标时长 < 0L || 本轮时间增量 < 0L) {
            throw new IllegalArgumentException("适应时间不能为负数");
        }
        已完成成果状态 = Objects.requireNonNull(已完成成果状态, "已完成成果状态").copy();
        过程状态 = Objects.requireNonNull(过程状态, "过程状态").copy();
        新增成果 = Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(新增成果, "新增成果")));
    }

    @Override
    public CompoundTag 已完成成果状态() {
        return 已完成成果状态.copy();
    }

    @Override
    public CompoundTag 过程状态() {
        return 过程状态.copy();
    }
}
