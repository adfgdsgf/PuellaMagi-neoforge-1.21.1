package com.v2t.puellamagi.system.resource;

import net.minecraft.resources.ResourceLocation;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.TreeMap;
import java.util.function.IntSupplier;

/** 每名玩家一份。不依赖技能表，来源也可以是领域、飞行器或其他持续效果。 */
public final class 出力分配 {
    private record 占用(int 额度, IntSupplier 计量, Runnable 结束) {}
    private final LinkedHashMap<ResourceLocation, 占用> 持续 = new LinkedHashMap<>();
    // 到期时刻相同的调用合并。无脉冲时不做逐刻扫描。
    private final TreeMap<Long, Integer> 到期释放 = new TreeMap<>();
    private int 脉冲;
    private boolean 免耗;

    /** 持续来源和所需额度保留，免耗时不记实际占用。切回收费时按原需求重新收缩。 */
    void 设置免耗(boolean free) {
        if (免耗 == free) return;
        免耗 = free;
        到期释放.clear();
        脉冲 = 0;
    }

    public int 用量(long now) {
        if (免耗) return 0;
        while (!到期释放.isEmpty() && 到期释放.firstKey() <= now)
            脉冲 -= 到期释放.pollFirstEntry().getValue();
        long sum = 脉冲;
        for (var value : 持续.values()) sum += value.额度();
        return (int)Math.min(sum,Integer.MAX_VALUE);
    }

    public boolean 已占用(ResourceLocation source) { return 持续.containsKey(source); }

    /** 整数额度向下取余，改档时先扣除同一来源的旧额度。 */
    public int 空余(ResourceLocation 来源, float 上限, long 时刻) {
        if (免耗) return Integer.MAX_VALUE;
        if (!Float.isFinite(上限)) return 0;
        var 原占用 = 持续.get(来源);
        int 已用 = 用量(时刻) - (原占用 == null ? 0 : 原占用.额度());
        return (int)Math.max(0, (double)上限 - 已用);
    }

    public boolean 可容纳(ResourceLocation source, int amount, float limit, long now) {
        return amount > 0 && amount <= 空余(source, limit, now);
    }

    public boolean 调整(ResourceLocation source, int amount, float limit, long now, Runnable end) {
        return 调整(source, () -> amount, limit, now, end);
    }

    /** 记录重算方式。仅在影响用量的条件发生变化时重算，不按刻回调。 */
    public boolean 调整(ResourceLocation source, IntSupplier meter, float limit, long now, Runnable end) {
        int amount = meter.getAsInt();
        if (!可容纳(source, amount, limit, now)) return false;
        持续.put(source, new 占用(amount, meter, java.util.Objects.requireNonNull(end)));
        return true;
    }

    public void 重新计量() {
        持续.replaceAll((id, old) -> new 占用(old.计量.getAsInt(), old.计量, old.结束));
    }

    /** 脉冲占用区间为 [起始, 起始 + 持续刻数)，已付费的脉冲不随掌控重算。 */
    public boolean 脉冲(int 额度, float 上限, long 起始, int 持续刻数) {
        if (持续刻数 <= 0 || !可容纳(null, 额度, 上限, 起始)) return false;
        if (免耗) return true;
        到期释放.merge(Math.addExact(起始, 持续刻数), 额度, Math::addExact);
        脉冲 += 额度;
        return true;
    }

    public void 释放(ResourceLocation source) {
        var old = 持续.remove(source);
        if (old != null) old.结束().run();
    }

    /** 上限突然下降时优先停止最后开启的效果，保持余下的投入不变。 */
    public void 收缩(float limit, long now) {
        while (!持续.isEmpty() && 用量(now) > limit) 释放(持续.lastEntry().getKey());
    }

    public void 清空() {
        for (var id : List.copyOf(持续.keySet())) 释放(id);
        到期释放.clear();
        脉冲 = 0;
    }
}
