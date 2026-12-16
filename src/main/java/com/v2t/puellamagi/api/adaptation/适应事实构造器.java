package com.v2t.puellamagi.api.adaptation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import java.util.LinkedHashSet;
import java.util.Set;

/** 构造标准适应事实描述的无状态工具。 */
public final class 适应事实构造器 {
    private 适应事实构造器() {}

    public static 适应证据描述 创建(Set<ResourceLocation> 后果, Set<ResourceLocation> 来源,
                                     Set<ResourceLocation> 附加特征, CompoundTag 数据) {
        return new 适应证据描述(
                new LinkedHashSet<>(后果),
                new LinkedHashSet<>(来源),
                new LinkedHashSet<>(附加特征),
                数据.copy());
    }

    public static ResourceLocation 特征(String 路径) {
        return ResourceLocation.fromNamespaceAndPath("puellamagi", 路径);
    }

}
