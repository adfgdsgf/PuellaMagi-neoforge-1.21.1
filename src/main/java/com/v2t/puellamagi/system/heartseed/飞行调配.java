package com.v2t.puellamagi.system.heartseed;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.physics.有限推力;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** 普通移动和疾跑共用一份调配，实际推力由服务端提供。 */
public record 飞行调配(int 速度, int 起步, int 变向, int 刹停) {
    public static final int 满度 = 100;
    public static final 飞行调配 默认 = new 飞行调配(满度 / 2, 满度, 满度 / 2, 满度);
    private static final Codec<Integer> 刻度 = Codec.intRange(0, 满度);
    public static final Codec<飞行调配> 编码 = RecordCodecBuilder.create(b -> b.group(
            刻度.fieldOf("pace").forGetter(飞行调配::速度),
            刻度.fieldOf("launch").forGetter(飞行调配::起步),
            刻度.fieldOf("turn").forGetter(飞行调配::变向),
            刻度.fieldOf("brake").forGetter(飞行调配::刹停)
    ).apply(b, 飞行调配::new));

    // 只在读旧存档时合并。优先保留日常设置，若它未改动则保留加速时的设置。
    private record 旧调配(飞行调配 普通, 飞行调配 加速) {}
    public static final Codec<飞行调配> 存档 = Codec.withAlternative(编码,
            RecordCodecBuilder.<旧调配>create(b -> b.group(
                    编码.fieldOf("cruise").forGetter(旧调配::普通),
                    编码.fieldOf("sprint").forGetter(旧调配::加速)
            ).apply(b, 旧调配::new)), 旧 -> 默认.equals(旧.普通()) ? 旧.加速() : 旧.普通());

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

    public static 飞行调配 读取(Player 玩家) {
        return 玩家.getExistingData(模组附件.飞行偏好).orElse(默认);
    }

    public void 保存(ServerPlayer 玩家) {
        if (!equals(读取(玩家)) && 技能管理器.获取可用技能(玩家).contains(基础技能.飞行.获取ID()))
            玩家.setData(模组附件.飞行偏好, this);
    }
}
