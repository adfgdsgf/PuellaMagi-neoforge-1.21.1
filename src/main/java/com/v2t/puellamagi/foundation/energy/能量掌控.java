package com.v2t.puellamagi.foundation.energy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;

/** 一个能量体系一份。百分数表示通过该环节的比例，不代表经验或等级。 */
public record 能量掌控(int 通用, Map<String,Integer> 专项) {
    public static final int 最低 = 1, 无损 = 100;
    public static final 能量掌控 默认 = new 能量掌控(无损, Map.of());
    private static final Codec<Integer> 比例 = Codec.intRange(最低,无损);
    public static final Codec<能量掌控> CODEC = RecordCodecBuilder.create(i -> i.group(
            比例.fieldOf("control").forGetter(能量掌控::通用),
            Codec.unboundedMap(Codec.STRING,比例).fieldOf("techniques").forGetter(能量掌控::专项)
    ).apply(i,能量掌控::new));

    public 能量掌控 {
        专项 = Map.copyOf(专项);
        校验(通用);
        专项.values().forEach(能量掌控::校验);
    }

    private static void 校验(int value) {
        if (value < 最低 || value > 无损) throw new IllegalArgumentException("Invalid retention percentage");
    }

    public 能量掌控 调整通用(int value) { return new 能量掌控(value,专项); }
    public 能量掌控 调整专项(String key,int value) {
        var values = new HashMap<>(专项);
        if (value == 无损) values.remove(key);
        else values.put(key,value);
        return new 能量掌控(通用,values);
    }

    public 转换效率 基础效率() {
        return 通用 == 无损 ? 转换效率.无损 : new 转换效率(通用, 无损);
    }

    public 转换效率 效率(String key) {
        int kept = 通用 * 专项.getOrDefault(key,无损);
        return kept == 无损*无损 ? 转换效率.无损 : new 转换效率(kept,无损*无损);
    }
}
