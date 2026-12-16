// 文件路径: src/main/java/com/v2t/puellamagi/api/calamity/灾厄适用场景.java

package com.v2t.puellamagi.api.calamity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 灾厄适用场景（PVP / PVE 区分）
 *
 * <h2>解决什么</h2>
 * 同一种灾厄对"玩家目标"和"非玩家生物目标"的价值天差地别：有些招式整玩家很狠、整怪没意义，
 * 反之亦然。本枚举让<b>每个灾厄自己声明</b>它适用于哪类目标，调度器按"目标是不是玩家"统一过滤，
 * 不在调度器里写 {@code if(灾厄==xxx)} 硬编码。
 *
 * <h2>判定口径</h2>
 * 仅看"被标记的目标本身是不是玩家"——玩家 → PVP 语境；非玩家生物 → PVE 语境。
 */
public enum 灾厄适用场景 {

    /** 仅对玩家目标有效（PVP 向） */
    仅玩家目标,

    /** 仅对非玩家生物目标有效（PVE 向） */
    仅非玩家目标,

    /** 对任意目标都有效（如纯伤害类：铁砧/落雷/坠石） */
    通用;

    /**
     * 判断本场景是否适用于给定目标
     *
     * @param 目标 被标记的实体
     * @return true=适用（可参与抽取），false=不适用（本次排除）
     */
    public boolean 适用于(LivingEntity 目标) {
        boolean 是玩家 = 目标 instanceof Player;
        return switch (this) {
            case 仅玩家目标 -> 是玩家;
            case 仅非玩家目标 -> !是玩家;
            case 通用 -> true;
        };
    }
}
