package com.v2t.puellamagi.system.heartseed.flow;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.*;
import java.util.function.IntUnaryOperator;

/** 格号是连线的端点。移动星纹时同时重映射所有引用，删除时清掉所有相关连线。 */
public final class 魔力构型 {
    public static final int 容量 = 40;
    // 画布的相对坐标，分辨率与界面缩放不影响存档。
    public static final int 横向 = 256, 纵向 = 144;
    private static final int 地址数 = 横向 * 纵向;
    private static final Codec<Integer> 位置 = Codec.intRange(0, 地址数 - 1);

    // 40 次连乘仍需保证长度平方为有限数，避免极端输入污染世界坐标。
    public static final double 数值边界 = 1000;
    private record 存档星(int 格,String 名,List<Integer> 来路,Optional<Double> 数,int 脉宽) {
        DataResult<星> 还原() {
            // 老图的固定系数只在读档时翻译一次，运行时统一使用倍率、周期。
            var 纹 = switch (名) {
                case "double","half","reverse" -> 星纹.倍率;
                case "beat" -> 星纹.循环;
                default -> 星纹.解析(名);
            };
            if (纹==null) return DataResult.error(() -> "Unknown rune");
            double 默认值 = switch (名) {
                case "double" -> 2;
                case "half" -> .5;
                case "reverse" -> -1;
                default -> 纹.初值;
            };
            return DataResult.success(new 星(格,纹,来路,数.orElse(默认值),名.equals("beat") ? 10 : 脉宽));
        }
    }

    public record 星(int 格, 星纹 纹, List<Integer> 来路, double 数, int 脉宽) {
        public 星 { 来路 = List.copyOf(来路); }
        public 星(int 格,星纹 纹,List<Integer> 来路) { this(格,纹,来路,纹.初值,1); }
        星 重排(int 位,List<Integer> 新来路) { return new 星(位,纹,新来路,数,脉宽); }
        private static final Codec<星> 编码 = RecordCodecBuilder.<存档星>create(b -> b.group(
                位置.fieldOf("at").forGetter(存档星::格),
                Codec.STRING.fieldOf("kind").forGetter(存档星::名),
                Codec.list(位置, 0, 容量 - 1).fieldOf("from").forGetter(存档星::来路),
                Codec.doubleRange(-数值边界,数值边界).optionalFieldOf("number").forGetter(存档星::数),
                Codec.intRange(1,20).optionalFieldOf("width",1).forGetter(存档星::脉宽)
        ).apply(b, 存档星::new)).comapFlatMap(存档星::还原,
                s -> new 存档星(s.格,s.纹.getSerializedName(),s.来路,
                        s.数==s.纹.初值 ? Optional.empty() : Optional.of(s.数),s.脉宽));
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
        路 = new 星路(this);
    }

    public static DataResult<魔力构型> 编排(List<星> 草稿) {
        if (草稿.size() > 容量) return DataResult.error(() -> "Star chart full");
        Map<Integer, 星> 图 = new LinkedHashMap<>();
        for (var 点 : 草稿) {
            if (点.格 < 0 || 点.格 >= 地址数 || 图.put(点.格, 点) != null)
                return DataResult.error(() -> "Invalid star position");
            if (!Double.isFinite(点.数) || Math.abs(点.数)>数值边界 || 点.脉宽<1 || 点.脉宽>20
                    || !点.纹.有入口() && !点.来路.isEmpty() || new HashSet<>(点.来路).size() != 点.来路.size())
                return DataResult.error(() -> "Invalid star inputs");
        }
        var 已排 = new LinkedHashSet<Integer>();
        while (已排.size() < 图.size()) {
            int 之前 = 已排.size();
            for (var 点 : 草稿) {
                if (已排.contains(点.格) || !已排.containsAll(点.来路)) continue;
                int 数量 = 0;
                for (int 源 : 点.来路) {
                    var 入 = 图.get(源);
                    if (入.纹==星纹.数字 && (++数量>1 || !点.纹.接收数字()
                            || 点.纹.量纲==星纹.单位.秒 && 入.数<=0))
                        return DataResult.error(() -> "Invalid numeric link");
                }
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

    public 魔力构型 写数(int 格,double 值) {
        var 点=取(格);
        if (点==null || 点.纹!=星纹.数字 || 点.数==值) return this;
        return 编排(顺序.stream().map(s -> s==点 ? new 星(格,s.纹,s.来路,值,s.脉宽) : s).toList()).result().orElse(this);
    }

    public double 数值(星 点) {
        for (int 源 : 点.来路) if (取(源).纹==星纹.数字) return 取(源).数;
        return 点.数;
    }

    public 魔力构型 移动(int 从, int 到) {
        if (取(从) == null || 取(到) != null) return this;
        IntUnaryOperator 映射 = i -> i == 从 ? 到 : i;
        return 编排(顺序.stream().map(s -> s.重排(映射.applyAsInt(s.格),
                s.来路.stream().mapToInt(映射::applyAsInt).boxed().toList())).toList()).result().orElse(this);
    }

    public 魔力构型 移除(int 格) {
        if (取(格) == null) return this;
        return 编排(顺序.stream().filter(s -> s.格 != 格)
                .map(s -> s.重排(s.格, s.来路.stream().filter(i -> i != 格).toList())).toList()).getOrThrow();
    }

    public boolean 已连接(int 从,int 到) {
        return 取(到)!=null && 取(到).来路.contains(从);
    }

    public 魔力构型 连线(int 从,int 到) { return 修改连接(从,到,true); }
    public 魔力构型 断开(int 从,int 到) { return 修改连接(从,到,false); }

    private 魔力构型 修改连接(int 从,int 到,boolean 接通) {
        if (从==到 || 取(从)==null || 取(到)==null || 已连接(从,到)==接通) return this;
        var 来路 = new ArrayList<>(取(到).来路);
        if (接通) 来路.add(从);
        else 来路.remove(Integer.valueOf(从));
        return 编排(顺序.stream().map(s -> s.格==到 ? s.重排(到,来路) : s).toList()).result().orElse(this);
    }
}
