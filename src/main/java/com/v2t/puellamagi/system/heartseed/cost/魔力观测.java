package com.v2t.puellamagi.system.heartseed.cost;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.measurement.逐刻统计;
import com.v2t.puellamagi.system.resource.资源观测;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import net.minecraft.server.level.ServerPlayer;

import java.util.EnumMap;

/** 分开记录不同量纲。只描述已经发生的结果，不推断用途，不修改掌控。 */
public final class 魔力观测 extends 资源观测 {
    public enum 指标 { 占用, 张力, 承伤, 迎击能量, 断裂, 魔力弹命中 }

    private final EnumMap<指标, 逐刻统计> channels = new EnumMap<>(指标.class);

    public 魔力观测() {
        super(魔力值.ID);
        for (var key : 指标.values()) channels.put(key, new 逐刻统计());
    }

    public static void 记录(ServerPlayer owner, 指标 key, double value) {
        if (value > 0 && 当前(owner) instanceof 魔力观测 sample) sample.channels.get(key).计入(value);
    }

    @Override protected void 出力变化(int used) {
        // 瞬发可能在世界时间递增前完成。同一刻反复同步用量不能重复累加。
        channels.get(指标.占用).取高(used);
    }

    @Override protected void 采样(ServerPlayer player) {
        // 直接读分配表，不经 HUD 镜像，也不触发收缩或重新计量。
        if (player.hasData(模组附件.出力分配表)) {
            var table = player.getData(模组附件.出力分配表);
            出力变化(table.用量(player.level().getGameTime()));
        }
        channels.values().forEach(逐刻统计::结算);
    }

    public 逐刻统计.读数 读取(指标 key) { return channels.get(key).读取(); }
}
