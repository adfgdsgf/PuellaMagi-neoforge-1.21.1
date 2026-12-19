package com.v2t.puellamagi.foundation.operation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** 仅判断候选能否参与。候选的含义、范围、优先级与实际授权留给各自的调用方。 */
public record 选择名单<E extends Enum<E>>(boolean 排除, Set<E> 标记) {
    public 选择名单 { 标记 = Set.copyOf(标记); }

    public boolean 允许(E 项) { return 排除 != 标记.contains(项); }
    public boolean 有可用项(E[] 候选) { return Arrays.stream(候选).anyMatch(this::允许); }
    public 选择名单<E> 改模式(boolean 排除) { return new 选择名单<>(排除,标记); }

    /** 同级的组合项直接操作它包含的候选，不保存另一套可互相矛盾的标记。 */
    public 选择名单<E> 切换(Set<E> 组) {
        if (组.isEmpty()) return this;
        var 新 = EnumSet.copyOf(组);
        新.addAll(标记);
        if (标记.containsAll(组)) 新.removeAll(组);
        return new 选择名单<>(排除,新);
    }

    public static <E extends Enum<E>> Codec<选择名单<E>> 编码(Codec<E> 单项, E[] 全部) {
        return RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.fieldOf("exclude").forGetter(选择名单::排除),
                单项.listOf(0,全部.length).fieldOf("entries").forGetter(选择名单::有序标记))
                .apply(i,(排除,项目) -> new 选择名单<>(排除,Set.copyOf(项目))));
    }

    /**
     * 控制权等需要明确授权的名单，按实际生效项保存。增加候选后，旧排除名单也不会自动取得新权限。
     * 排除与否只决定还原到编辑界面时的勾选方式。
     */
    public static <E extends Enum<E>> Codec<选择名单<E>> 按生效项编码(Codec<E> 单项, Class<E> 类型) {
        var 候选=List.of(类型.getEnumConstants());
        return RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.fieldOf("exclude").forGetter(选择名单::排除),
                单项.listOf(0,候选.size()).fieldOf("allowed")
                        .forGetter(v -> 候选.stream().filter(v::允许).toList()))
                .apply(i,(排除,生效) -> {
                    var 名单=new 选择名单<>(false,Set.copyOf(生效));
                    return 排除 ? 名单.反选(类型) : 名单;
                }));
    }

    /** 改变名单表示，保留原有的生效项。 */
    private 选择名单<E> 反选(Class<E> 类型) {
        var 新=EnumSet.allOf(类型);
        新.removeAll(标记);
        return new 选择名单<>(!排除,新);
    }

    private List<E> 有序标记() { return 标记.stream().sorted().toList(); }
}
