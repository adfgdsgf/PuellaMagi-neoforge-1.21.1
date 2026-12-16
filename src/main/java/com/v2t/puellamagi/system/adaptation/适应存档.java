package com.v2t.puellamagi.system.adaptation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/** 适应存档中的可选资源标识读取规则。 */
final class 适应存档 {
    private 适应存档() {}

    static ResourceLocation 读取可选ID(CompoundTag 数据, String 键) {
        String 值 = 数据.getString(键);
        if (值.isEmpty()) return null;
        ResourceLocation ID = ResourceLocation.tryParse(值);
        // 空路径不能指向适应路线，也可能是旧加载器将缺失字段解析后写回的值。
        return ID == null || ID.getPath().isEmpty() ? null : ID;
    }
}
