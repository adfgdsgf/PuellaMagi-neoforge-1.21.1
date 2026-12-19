package com.v2t.puellamagi.system.development;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.system.skill.技能条目;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** 玩家自制技能使用独立条目，共用基础技能的会话。选用只改变引用，原有存档字段保持不变。 */
public final class 技能作品集<T> {
    public record 作品<T>(ResourceLocation id, String 名称, T 参数) {}

    public static <T> Codec<技能作品集<T>> 编码(ResourceLocation 基础, Codec<T> 参数) {
        Codec<作品<T>> 单项 = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(作品::id),
                Codec.string(1, 技能条目.名称长度).fieldOf("name").forGetter(作品::名称),
                参数.fieldOf("properties").forGetter(作品::参数)).apply(i, 作品::new));
        return RecordCodecBuilder.create(i -> i.group(
                单项.listOf().fieldOf("skills").forGetter(v -> List.copyOf(v.所有.values())),
                ResourceLocation.CODEC.fieldOf("selected").forGetter(技能作品集::当前))
                .apply(i, (列表, id) -> new 技能作品集<>(基础, 列表, id)));
    }

    private final ResourceLocation 基础;
    private final Map<ResourceLocation,作品<T>> 所有;
    private final Map<ResourceLocation,String> 名册;
    private final ResourceLocation 当前;

    public 技能作品集(ResourceLocation 基础) { this(基础, List.of(), 基础); }

    private 技能作品集(ResourceLocation 基础, List<作品<T>> 列表, ResourceLocation 选中) {
        this.基础 = 基础;
        var 记录 = new LinkedHashMap<ResourceLocation,作品<T>>();
        var 名称 = new LinkedHashMap<ResourceLocation,String>();
        for (var 项 : 列表) {
            记录.put(项.id, 项);
            名称.put(项.id, 项.名称);
        }
        所有 = Collections.unmodifiableMap(记录);
        名册 = Collections.unmodifiableMap(名称);
        当前 = 所有.containsKey(选中) ? 选中 : 基础;
    }

    private 技能作品集(技能作品集<T> 原, ResourceLocation 选中) {
        基础 = 原.基础;
        所有 = 原.所有;
        名册 = 原.名册;
        当前 = 选中;
    }

    public Map<ResourceLocation,String> 名册() { return 名册; }
    public ResourceLocation 当前() { return 当前; }
    public Optional<作品<T>> 查找(ResourceLocation id) { return Optional.ofNullable(所有.get(id)); }
    public boolean 可命名(ResourceLocation id, String 名称) { return 技能条目.可命名(名册, id, 名称); }

    public 技能作品集<T> 选用(ResourceLocation id) {
        return 当前.equals(id) || !(基础.equals(id) || 所有.containsKey(id)) ? this : new 技能作品集<>(this,id);
    }

    public 技能作品集<T> 保存(ResourceLocation id, String 名称, T 参数) {
        if (!可命名(id,名称)) return this;
        boolean 创建 = id.equals(基础);
        if (!创建 && !所有.containsKey(id)) return this;
        var 编号 = 创建 ? 技能条目.编号(基础,UUID.randomUUID()) : id;
        var 记录 = new LinkedHashMap<>(所有);
        记录.put(编号,new 作品<>(编号,名称,参数));
        return new 技能作品集<>(基础,List.copyOf(记录.values()),当前);
    }

    public 技能作品集<T> 删除(ResourceLocation id) {
        if (!所有.containsKey(id)) return this;
        return new 技能作品集<>(基础,所有.values().stream().filter(s -> !s.id.equals(id)).toList(),当前);
    }
}
