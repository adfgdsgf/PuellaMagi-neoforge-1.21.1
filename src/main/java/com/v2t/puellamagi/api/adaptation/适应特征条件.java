package com.v2t.puellamagi.api.adaptation;

import net.minecraft.resources.ResourceLocation;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/** 现象对证据事实的匹配条件。 */
public record 适应特征条件(
        Set<ResourceLocation> 要求后果,
        Set<ResourceLocation> 要求来源,
        Set<ResourceLocation> 要求附加特征
) {
    public 适应特征条件 {
        要求后果 = 只读(要求后果, "要求后果");
        要求来源 = 只读(要求来源, "要求来源");
        要求附加特征 = 只读(要求附加特征, "要求附加特征");
    }
    public static 适应特征条件 后果与来源(Set<ResourceLocation> 后果, Set<ResourceLocation> 来源) {
        return new 适应特征条件(后果, 来源, Set.of());
    }
    public boolean 匹配(适应证据描述 描述) {
        if (描述 == null) return false;
        return 描述.后果().containsAll(要求后果)
                && 描述.来源().containsAll(要求来源)
                && 描述.附加特征().containsAll(要求附加特征);
    }
    public boolean 是否无要求() {
        return 要求后果.isEmpty() && 要求来源.isEmpty() && 要求附加特征.isEmpty();
    }
    private static Set<ResourceLocation> 只读(Set<ResourceLocation> 集合, String 名称) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(集合, 名称)));
    }
}
