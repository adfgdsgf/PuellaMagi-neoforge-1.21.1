package com.v2t.puellamagi.api.adaptation;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** 按稳定键承载可扩展的适应判定事实，不把各事实类型扩展成快照字段。 */
public final class 适应事实快照 {
    private final Map<ResourceLocation, Object> 值;

    public 适应事实快照(Map<ResourceLocation, ?> 值) {
        Map<ResourceLocation, Object> 副本 = new LinkedHashMap<>();
        Objects.requireNonNull(值, "值").forEach((键, 项) -> {
            Objects.requireNonNull(键, "事实键");
            Objects.requireNonNull(项, "事实值");
            副本.put(键, 项 instanceof Set<?> 集合 ? Set.copyOf(集合) : 项);
        });
        this.值 = Collections.unmodifiableMap(副本);
    }

    public static 适应事实快照 空() {
        return new 适应事实快照(Map.of());
    }

    public boolean 包含(ResourceLocation 键) {
        return 值.containsKey(Objects.requireNonNull(键, "键"));
    }

    public <T> Optional<T> 获取(ResourceLocation 键, Class<T> 类型) {
        Object 值对象 = 值.get(Objects.requireNonNull(键, "键"));
        if (!Objects.requireNonNull(类型, "类型").isInstance(值对象)) return Optional.empty();
        return Optional.of(类型.cast(值对象));
    }

    public Set<ResourceLocation> 键集合() {
        return 值.keySet();
    }

    public Map<ResourceLocation, Object> 值视图() {
        return 值;
    }
}
