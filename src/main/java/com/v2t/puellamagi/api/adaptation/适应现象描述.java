package com.v2t.puellamagi.api.adaptation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/** 现象的内容描述，不绑定具体 Minecraft 事件。 */
public record 适应现象描述(ResourceLocation ID, int 级别, Set<ResourceLocation> 标签, CompoundTag 参数) {
    public 适应现象描述 {
        Objects.requireNonNull(ID, "现象ID");
        if (级别 < 0) throw new IllegalArgumentException("现象级别不能为负数");
        标签 = Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(标签, "标签")));
        参数 = Objects.requireNonNull(参数, "参数").copy();
    }
    @Override public CompoundTag 参数() { return 参数.copy(); }
}
