package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.api.resource.I资源池;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.本相;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import net.minecraft.resources.ResourceLocation;

/** 只在读取时构造，不持有玩家或第二份可变余额。 */
public record 心之种读数(开华阶段 阶段, 刻度 魔力, 刻度 出力, 刻度 完整度) {
    public 心之种读数(开华阶段 stage, 刻度 mana, 刻度 output) {
        this(stage, mana, output, new 刻度(1, 1));
    }

    public static 心之种读数 读取(int stage, I资源池 pool) {
        return new 心之种读数(开华阶段.读取(stage), 刻度.读取(pool, 魔力值.ID),
                刻度.读取(pool, 出力占用.ID), 刻度.读取(pool, 本相.ID));
    }

    /** 尚未收到本相资源同步时，避免短暂显示破碎状态。 */
    public float 损伤比例() { return 完整度.上限() > 0 ? 1 - 完整度.比例() : 0; }

    public record 刻度(float 当前, float 上限) {
        public 刻度 {
            上限 = Float.isFinite(上限) ? Math.max(0, 上限) : 0;
            当前 = Float.isFinite(当前) ? Math.clamp(当前, 0f, 上限) : 0;
        }

        static 刻度 读取(I资源池 pool, ResourceLocation id) {
            return new 刻度(pool.获取当前值(id), pool.获取有效上限(id));
        }

        public float 比例() { return 上限 == 0 ? 0 : 当前 / 上限; }
        public float 空余() { return 上限 - 当前; }
    }
}
