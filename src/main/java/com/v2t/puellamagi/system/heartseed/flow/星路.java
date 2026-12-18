package com.v2t.puellamagi.system.heartseed.flow;

import net.minecraft.world.phys.Vec3;

import java.util.*;

import static com.v2t.puellamagi.system.heartseed.flow.魔力构型.星;

/** 只运行能从源头到达施力端的路径。同刻先求合力，再按比例共用一份冲量。 */
public final class 星路 {
    private record 支路(星纹 纹, int[] 来路) {}
    private final List<支路> 有效;
    private final BitSet 已通;
    private final Set<星纹> 所需 = EnumSet.noneOf(星纹.class);

    星路(List<星> 顺序) {
        var 通 = new BitSet();
        for (var 点 : 顺序)
            if (点.纹().类 == 星纹.类别.取向 || 点.来路().stream().anyMatch(通::get)) 通.set(点.格());
        var 使用 = new BitSet();
        for (var 点 : 顺序.reversed()) {
            if (!通.get(点.格()) || !使用.get(点.格()) && 点.纹().类 != 星纹.类别.施力) continue;
            使用.set(点.格());
            点.来路().forEach(使用::set);
            所需.add(点.纹());
        }
        使用.and(通);
        已通 = 使用;
        var 索引 = new HashMap<Integer, Integer>();
        有效 = new ArrayList<>();
        for (var 点 : 顺序) {
            if (!使用.get(点.格())) continue;
            int[] 来路 = 点.来路().stream().filter(使用::get).mapToInt(索引::get).toArray();
            索引.put(点.格(), 有效.size());
            有效.add(new 支路(点.纹(), 来路));
        }
    }

    public boolean 已接通(int 格) { return 已通.get(格); }
    public boolean 可用() { return !有效.isEmpty(); }
    public boolean 需要(星纹 纹) { return 所需.contains(纹); }

    public record 合力(Vec3 移星, Vec3 推身, Vec3 拂物) {
        public 合力 分配(double 单位, double 上限) {
            double 和 = 移星.length() + 推身.length() + 拂物.length();
            double 倍率 = 和 == 0 ? 0 : Math.min(单位, 上限 / 和);
            return new 合力(移星.scale(倍率), 推身.scale(倍率), 拂物.scale(倍率));
        }
    }

    public 合力 推演(星纹.景象 景) {
        var 流 = new Vec3[有效.size()];
        var 末端 = new EnumMap<星纹, Vec3>(星纹.class);
        for (int n = 0; n < 有效.size(); n++) {
            var 点 = 有效.get(n);
            Vec3 合 = Vec3.ZERO;
            for (int i : 点.来路()) 合 = 合.add(流[i]);
            流[n] = 点.纹().求值(景, 合);
            if (点.纹().类 == 星纹.类别.施力) 末端.merge(点.纹(), 合, Vec3::add);
        }
        return new 合力(末端.getOrDefault(星纹.移星, Vec3.ZERO), 末端.getOrDefault(星纹.推身, Vec3.ZERO),
                末端.getOrDefault(星纹.拂物, Vec3.ZERO));
    }
}
