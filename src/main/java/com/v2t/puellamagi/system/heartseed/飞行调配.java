package com.v2t.puellamagi.system.heartseed;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.physics.有限推力;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** 玩家保存两种飞行习惯，服务器提供基础推力。调配只改变这份推力如何使用。 */
public record 飞行调配(方式 巡航, 方式 疾飞) {
    public static final int 满度 = 100;

    public record 方式(int 速度, int 起步, int 变向, int 刹停) {
        private static final Codec<Integer> 刻度 = Codec.intRange(0, 满度);
        public static final 方式 默认 = new 方式(满度/2, 满度, 满度/2, 满度);
        public static final Codec<方式> 编码 = RecordCodecBuilder.create(b -> b.group(
                刻度.fieldOf("pace").forGetter(方式::速度),
                刻度.fieldOf("launch").forGetter(方式::起步),
                刻度.fieldOf("turn").forGetter(方式::变向),
                刻度.fieldOf("brake").forGetter(方式::刹停)
        ).apply(b, 方式::new));

        // 中心为服务端基准。两端分别把对应权重提高一倍，避免一端完全无法起步或转弯。
        private static double 权重(double 基准, int 值) {
            double 偏移 = 2.0 * 值 / 满度 - 1;
            double 选中 = 基准 * (1 + Math.max(偏移, 0));
            double 其余 = (1 - 基准) * (1 + Math.max(-偏移, 0));
            return 选中 / (选中 + 其余);
        }

        public 有限推力 分配(double 冲量, double 基准推进, double 阻力) {
            double 推进 = 权重(基准推进, 速度);
            return new 有限推力(冲量, 推进, 阻力, (double)起步 / 满度,
                    权重(1 - 推进, 变向), (1 - 推进) * 刹停 / 满度);
        }
    }

    public static final 飞行调配 默认 = new 飞行调配(方式.默认, 方式.默认);
    public static final Codec<飞行调配> 编码 = RecordCodecBuilder.create(b -> b.group(
            方式.编码.fieldOf("cruise").forGetter(飞行调配::巡航),
            方式.编码.fieldOf("sprint").forGetter(飞行调配::疾飞)
    ).apply(b, 飞行调配::new));

    public 方式 选取(boolean 加速) { return 加速 ? 疾飞 : 巡航; }

    public 飞行调配 修改(boolean 加速, 方式 新值) {
        return 加速 ? new 飞行调配(巡航, 新值) : new 飞行调配(新值, 疾飞);
    }

    public static 飞行调配 读取(Player 玩家) {
        return 玩家.getExistingData(模组附件.飞行偏好).orElse(默认);
    }

    public void 保存(ServerPlayer 玩家) {
        if (!equals(读取(玩家)) && 技能管理器.获取可用技能(玩家).contains(基础技能.飞行.获取ID()))
            玩家.setData(模组附件.飞行偏好, this);
    }
}
