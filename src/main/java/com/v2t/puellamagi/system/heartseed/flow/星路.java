package com.v2t.puellamagi.system.heartseed.flow;

import net.minecraft.world.phys.Vec3;
import java.util.*;

/** 星图只编排一次。方向汇合时相加，条件同时满足才放行，数字只修饰接收者。 */
public final class 星路 {
    record 支路(星纹 纹, int[] 方向, int[] 条件, double 数, int 脉宽, boolean 自带按键) {}
    private final List<支路> 有效 = new ArrayList<>();
    private final BitSet 已通 = new BitSet();
    private final Set<星纹> 所需 = EnumSet.noneOf(星纹.class);

    星路(魔力构型 图) {
        var 方向 = new BitSet();
        for (var 点 : 图.星图()) {
            if (点.纹().类==星纹.类别.取向 || 点.来路().stream().anyMatch(方向::get))
                方向.set(点.格());
        }
        for (var 点 : 图.星图().reversed()) {
            if (点.纹().类==星纹.类别.施力 && 方向.get(点.格())) 已通.set(点.格());
            if (!已通.get(点.格())) continue;
            for (int 源 : 点.来路()) {
                var 类 = 图.取(源).纹().类;
                if (方向.get(源) || 类==星纹.类别.条件 || 类==星纹.类别.数值) 已通.set(源);
            }
        }
        var 索引 = new HashMap<Integer,Integer>();
        for (var 点 : 图.星图()) {
            if (!已通.get(点.格()) || 点.纹()==星纹.数字) continue;
            int[] 向 = 点.来路().stream().filter(方向::get).mapToInt(索引::get).toArray();
            int[] 门 = 点.来路().stream().filter(i -> 索引.containsKey(i) && !方向.get(i)).mapToInt(索引::get).toArray();
            boolean 自带按键 = 点.纹()==星纹.按住 || 点.纹()==星纹.切换 || 点.来路().stream()
                    .filter(索引::containsKey).anyMatch(i -> 有效.get(索引.get(i)).自带按键());
            索引.put(点.格(),有效.size());
            所需.add(点.纹());
            有效.add(new 支路(点.纹(),向,门,图.数值(点),点.脉宽(),自带按键));
        }
    }

    public boolean 已接通(int 格) { return 已通.get(格); }
    public boolean 可用() { return !有效.isEmpty(); }
    public boolean 需要(星纹 纹) { return 所需.contains(纹); }
    public 星路运行 启动() { return new 星路运行(有效); }

    public record 合力(Vec3 移星, Vec3 推身, Vec3 拂物) {
        public 合力 分配(double 单位, double 上限) {
            double 和 = 移星.length() + 推身.length() + 拂物.length();
            double 倍率 = 和 == 0 ? 0 : Math.min(单位, 上限 / 和);
            return new 合力(移星.scale(倍率), 推身.scale(倍率), 拂物.scale(倍率));
        }
    }
}
