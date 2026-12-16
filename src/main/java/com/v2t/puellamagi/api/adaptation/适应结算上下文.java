package com.v2t.puellamagi.api.adaptation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/** 最终结果判定所需的通用上下文。核心不解释结果数据。 */
public record 适应结算上下文(ResourceLocation 现象ID, CompoundTag 结果数据) {
    public 适应结算上下文 {
        Objects.requireNonNull(现象ID, "现象ID");
        结果数据 = Objects.requireNonNull(结果数据, "结果数据").copy();
    }

    @Override
    public CompoundTag 结果数据() {
        return 结果数据.copy();
    }
}
