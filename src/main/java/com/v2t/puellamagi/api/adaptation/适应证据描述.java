package com.v2t.puellamagi.api.adaptation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/** 一次遭遇可被内容模块用于匹配的事实描述。 */
public record 适应证据描述(
        Set<ResourceLocation> 后果,
        Set<ResourceLocation> 来源,
        Set<ResourceLocation> 附加特征,
        CompoundTag 数据
) {
    public 适应证据描述 {
        后果 = 只读(后果, "后果");
        来源 = 只读(来源, "来源");
        附加特征 = 只读(附加特征, "附加特征");
        数据 = Objects.requireNonNull(数据, "数据").copy();
    }
    @Override public CompoundTag 数据() { return 数据.copy(); }
    private static Set<ResourceLocation> 只读(Set<ResourceLocation> 集合, String 名称) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(集合, 名称)));
    }
}
