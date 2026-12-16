package com.v2t.puellamagi.system.soulgem.data;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;

/**
 * 单个伤害类型的假死环境保护状态。
 *
 * <p>本类只保存状态并执行状态转移，不依赖配置，也不负责判断伤害来源。</p>
 */
public final class 假死环境保护数据 {

    private final ResourceKey<DamageType> 伤害类型;
    private long 保护结束时间;
    private int 连续触发次数;
    private long 上次触发时间;

    public 假死环境保护数据(ResourceKey<DamageType> 伤害类型) {
        this.伤害类型 = 伤害类型;
    }

    public ResourceKey<DamageType> 获取伤害类型() {
        return 伤害类型;
    }

    public long 获取保护结束时间() {
        return 保护结束时间;
    }

    public int 获取连续触发次数() {
        return 连续触发次数;
    }

    public long 获取上次触发时间() {
        return 上次触发时间;
    }

    public boolean 是否保护中(long 当前时间) {
        return 当前时间 < 保护结束时间;
    }

    /**
     * 记录一次遭遇并返回本次连续触发次数。
     */
    public int 记录触发(long 当前时间, long 连续判定窗口) {
        if (连续触发次数 > 0 && 当前时间 - 上次触发时间 <= 连续判定窗口) {
            连续触发次数++;
        } else {
            连续触发次数 = 1;
        }
        上次触发时间 = 当前时间;
        return 连续触发次数;
    }

    public void 设置保护结束时间(long 保护结束时间) {
        this.保护结束时间 = 保护结束时间;
    }
}
