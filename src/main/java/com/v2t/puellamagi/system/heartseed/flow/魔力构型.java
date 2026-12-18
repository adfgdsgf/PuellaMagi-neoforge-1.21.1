package com.v2t.puellamagi.system.heartseed.flow;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;

import java.util.*;
import java.util.function.IntUnaryOperator;

/** 格号是连线的端点。移动星纹时同时重映射所有引用，删除时清掉所有相关连线。 */
public final class 魔力构型 {
    public static final int 容量 = 40;
    // 画布的相对坐标，分辨率与界面缩放不影响存档。
    public static final int 横向 = 256, 纵向 = 144;
    private static final int 地址数 = 横向 * 纵向;
    private static final Codec<Integer> 位置 = Codec.intRange(0, 地址数 - 1);

    public record 星(int 格, 星纹 纹, List<Integer> 来路) {
        public 星 { 来路 = List.copyOf(来路); }
        private static final Codec<星> 编码 = RecordCodecBuilder.create(b -> b.group(
                位置.fieldOf("at").forGetter(星::格),
                StringRepresentable.fromEnum(星纹::values).fieldOf("kind").forGetter(星::纹),
                Codec.list(位置, 0, 容量 - 1).fieldOf("from").forGetter(星::来路)
        ).apply(b, 星::new));
    }

    public static final 魔力构型 默认 = new 魔力构型(Map.of(), List.of());
    public static final Codec<魔力构型> 编码 = Codec.list(星.编码, 0, 容量)
            .comapFlatMap(魔力构型::编排, 魔力构型::星图).optionalFieldOf("runes", 默认).codec();

    private final Map<Integer, 星> 星位;
    private final List<星> 顺序;
    private final 星路 路;

    private 魔力构型(Map<Integer, 星> 星位, List<星> 顺序) {
        this.星位 = Map.copyOf(星位);
        this.顺序 = List.copyOf(顺序);
        路 = new 星路(顺序);
    }

    public static DataResult<魔力构型> 编排(List<星> 草稿) {
        if (草稿.size() > 容量) return DataResult.error(() -> "Star chart full");
        Map<Integer, 星> 图 = new LinkedHashMap<>();
        for (var 点 : 草稿) {
            if (点.格 < 0 || 点.格 >= 地址数 || 图.put(点.格, 点) != null)
                return DataResult.error(() -> "Invalid star position");
            if (点.纹.类 == 星纹.类别.取向 && !点.来路.isEmpty() || new HashSet<>(点.来路).size() != 点.来路.size())
                return DataResult.error(() -> "Invalid star inputs");
        }
        var 已排 = new LinkedHashSet<Integer>();
        while (已排.size() < 图.size()) {
            int 之前 = 已排.size();
            for (var 点 : 草稿) {
                if (!已排.containsAll(点.来路)) continue;
                if (点.来路.stream().anyMatch(i -> 图.get(i).纹.类 == 星纹.类别.施力))
                    return DataResult.error(() -> "Invalid star output");
                已排.add(点.格);
            }
            if (之前 == 已排.size()) return DataResult.error(() -> "Broken or circular path");
        }
        return DataResult.success(new 魔力构型(图, 已排.stream().map(图::get).toList()));
    }

    public 星路 路() { return 路; }
    public 星 取(int 格) { return 星位.get(格); }
    public List<星> 星图() { return 顺序; }

    public 魔力构型 放置(int 格, 星纹 纹) {
        var 新图 = new ArrayList<>(顺序);
        新图.add(new 星(格, 纹, List.of()));
        return 编排(新图).result().orElse(this);
    }

    public 魔力构型 移动(int 从, int 到) {
        if (取(从) == null || 取(到) != null) return this;
        IntUnaryOperator 映射 = i -> i == 从 ? 到 : i;
        return 编排(顺序.stream().map(s -> new 星(映射.applyAsInt(s.格), s.纹,
                s.来路.stream().mapToInt(映射::applyAsInt).boxed().toList())).toList()).result().orElse(this);
    }

    public 魔力构型 移除(int 格) {
        if (取(格) == null) return this;
        return 编排(顺序.stream().filter(s -> s.格 != 格)
                .map(s -> new 星(s.格, s.纹, s.来路.stream().filter(i -> i != 格).toList())).toList()).getOrThrow();
    }

    public 魔力构型 连线(int 从, int 到) {
        if (从 == 到 || 取(从) == null || 取(到) == null) return this;
        var 来路 = new ArrayList<>(取(到).来路);
        if (!来路.remove(Integer.valueOf(从))) 来路.add(从);
        return 编排(顺序.stream().map(s -> s.格 == 到 ? new 星(到, s.纹, 来路) : s).toList()).result().orElse(this);
    }
}
