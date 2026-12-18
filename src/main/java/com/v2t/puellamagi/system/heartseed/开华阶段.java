package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.network.chat.Component;

public enum 开华阶段 {
    种("seed"), 芽("sprout"), 叶("leaf"), 蕾("bud"), 花("flower");

    private static final 开华阶段[] 顺序 = values();
    private final String key;
    开华阶段(String key) { this.key = key; }

    public static 开华阶段 当前(net.minecraft.world.entity.player.Player 玩家) {
        return 读取(玩家.getData(模组附件.变身能力).获取当前阶段索引());
    }
    public double 魔力倍率() { return 已构建本相() ? 2 : 1; }
    public boolean 已构建本相() { return compareTo(芽) >= 0; }

    public static int 数量() { return 顺序.length; }
    public static 开华阶段 读取(int index) { return index >= 0 && index < 数量() ? 顺序[index] : 种; }
    public Component 名称() { return Component.translatable("series.puellamagi.heart_seed.stage." + key); }
    public String 标识() { return key; }
}
