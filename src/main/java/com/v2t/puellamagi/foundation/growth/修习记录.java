package com.v2t.puellamagi.foundation.growth;

import com.mojang.serialization.Codec;
import java.util.Map;

/** 仅持久化已经形成的修习结果。键由能力体系定义，不包含技能槽、招式或方案标识。 */
public record 修习记录(Map<String,Double> 各项) {
    public static final 修习记录 空 = new 修习记录(Map.of());
    public static final Codec<修习记录> 编码 = Codec.unboundedMap(Codec.STRING,
            Codec.doubleRange(0, Double.MAX_VALUE)).xmap(修习记录::new, 修习记录::各项);

    public 修习记录 { 各项 = Map.copyOf(各项); }

    public double 程度(String 专项) { return 各项.getOrDefault(专项, 0d); }
    public double 掌握(String 专项) { return 修习规律.掌握(程度(专项)); }
}
