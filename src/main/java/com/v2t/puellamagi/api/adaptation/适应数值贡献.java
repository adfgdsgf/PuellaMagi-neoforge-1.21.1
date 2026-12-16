package com.v2t.puellamagi.api.adaptation;

import net.minecraft.resources.ResourceLocation;
import java.util.Objects;

/** 一个成果提供的增量值；相同类型必须采用相同单位，不包含玩家原有属性。 */
public record 适应数值贡献(ResourceLocation 类型, double 数值) {
    public 适应数值贡献 {
        Objects.requireNonNull(类型, "成果类型");
        if (!Double.isFinite(数值) || 数值 < 0.0D) {
            throw new IllegalArgumentException("成果贡献必须是有限的非负数");
        }
    }
}
