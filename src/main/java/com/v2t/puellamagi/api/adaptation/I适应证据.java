package com.v2t.puellamagi.api.adaptation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import java.util.Set;

/** 具体事件转换出的适应证据。 */
public interface I适应证据 {
    /** 旧内容可直接指定现象；新的适配器可返回 null，改用事实描述匹配。 */
    default ResourceLocation 获取现象ID() { return null; }
    default CompoundTag 获取数据() { return new CompoundTag(); }
    default 适应证据描述 获取描述() {
        return new 适应证据描述(Set.of(), Set.of(), Set.of(), 获取数据());
    }
}
