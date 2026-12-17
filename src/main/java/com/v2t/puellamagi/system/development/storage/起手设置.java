package com.v2t.puellamagi.system.development.storage;

import com.v2t.puellamagi.api.development.技巧;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/** 只持久化配方，随现有变身数据保存和清除。 */
public record 起手设置(CompoundTag 能力数据, ResourceLocation 技能) {
    private String 键() { return "opening/" + 技能; }

    public Optional<技巧> 读取() { return 能力数据.contains(键()) ? 技巧.解析(能力数据.getString(键())) : Optional.empty(); }
    public void 保存(技巧 recipe) { 能力数据.putString(键(), recipe.编码()); }
    public void 还原() { 能力数据.remove(键()); }
}
