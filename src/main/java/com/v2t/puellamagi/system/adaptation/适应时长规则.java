package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.core.config.适应配置;

/** 配置以秒表达，适应执行统一使用 tick。 */
public final class 适应时长规则 {
    private static final long 每秒tick = 20L;

    private 适应时长规则() {}

    public static long 按现象等级计算tick(int 现象等级) {
        return 按现象等级计算tick(现象等级, 适应配置.一级适应时长秒.get(), 适应配置.每级增加适应时长秒.get());
    }

    public static long 按现象等级计算tick(int 现象等级, int 一级秒数, int 每级增加秒数) {
        if (现象等级 < 1 || 一级秒数 < 1 || 每级增加秒数 < 0) {
            throw new IllegalArgumentException("适应时长参数无效");
        }
        return ((long) 一级秒数 + (long) (现象等级 - 1) * 每级增加秒数) * 每秒tick;
    }

    /** 根据已累计的强化进度计算成果值；进度1代表达到该成果的最大倍率。 */
    public static double 计算生命恢复(double 最高DPS, double 强化进度, double 最大倍率) {
        if (!Double.isFinite(最高DPS) || 最高DPS < 0.0D
                || !Double.isFinite(强化进度) || 强化进度 < 0.0D
                || !Double.isFinite(最大倍率) || 最大倍率 < 0.0D) {
            throw new IllegalArgumentException("生命恢复计算参数无效");
        }
        double 封顶进度 = Math.min(1.0D, 强化进度);
        return 最高DPS * 最大倍率 * 封顶进度;
    }

    /** 按累计强化进度缩短燃烧时间；进度达到1时燃烧无效。 */
    public static int 计算燃烧时间(int 原始tick, double 强化进度) {
        if (原始tick < 0 || !Double.isFinite(强化进度) || 强化进度 < 0.0D) {
            throw new IllegalArgumentException("燃烧时间参数无效");
        }
        double 有效进度 = Math.min(1.0D, 强化进度);
        return (int) Math.ceil(原始tick * (1.0D - 有效进度));
    }

    /** 火焰伤害频率进度达到上限时，火焰伤害完全无效。 */
    public static boolean 火焰伤害是否免疫(double 强化进度) {
        return 伤害是否完全无效(强化进度);
    }

    /** 燃烧持续时间进度达到上限时，燃烧状态完全清除。 */
    public static boolean 燃烧时间是否完全免疫(double 强化进度) {
        校验进度(强化进度, "燃烧持续时间");
        return 强化进度 >= 1.0D;
    }

    /** 统一计算一次伤害经过适应后仍会留下的比例。 */
    public static double 计算伤害剩余比例(double 强化进度) {
        校验进度(强化进度, "伤害适应");
        return 1.0D - Math.min(1.0D, 强化进度);
    }

    /** 伤害适应达到顶点后，整次伤害不再成立。 */
    public static boolean 伤害是否完全无效(double 强化进度) {
        校验进度(强化进度, "伤害适应");
        return 强化进度 >= 1.0D;
    }

    /** 单次火焰伤害按独立进度衰减；进度达到上限时倍率为零。 */
    public static double 计算火焰伤害倍率(double 强化进度) {
        return 计算伤害剩余比例(强化进度);
    }

    /** 根据玩家适应期间观察到的原版基准，计算连续火焰伤害的最小命中间隔。 */
    public static int 计算火焰伤害间隔(int 基准间隔, double 强化进度) {
        if (基准间隔 < 1) throw new IllegalArgumentException("火焰伤害基准间隔无效");
        校验进度(强化进度, "火焰伤害频率");
        double 有效倍率 = 计算火焰伤害倍率(强化进度);
        if (有效倍率 <= 0.0D) return Integer.MAX_VALUE;
        return (int) Math.ceil(基准间隔 / 有效倍率);
    }

    private static void 校验进度(double 强化进度, String 名称) {
        if (!Double.isFinite(强化进度) || 强化进度 < 0.0D) {
            throw new IllegalArgumentException(名称 + "参数无效");
        }
    }

    /** 按适应进度线性计算生命恢复间隔；进度0使用基础间隔，进度1使用配置最低间隔。 */
    public static long 计算生命恢复间隔tick(double 强化进度, long 基础间隔tick, long 最低间隔tick) {
        if (基础间隔tick < 1L || 最低间隔tick < 1L) {
            throw new IllegalArgumentException("生命恢复间隔参数无效");
        }
        校验进度(强化进度, "生命恢复间隔");
        long 目标间隔 = Math.min(基础间隔tick, 最低间隔tick);
        double 有效进度 = Math.min(1.0D, 强化进度);
        return Math.max(1L, Math.round(基础间隔tick + (目标间隔 - 基础间隔tick) * 有效进度));
    }

    /** 按间隔比例缩放单次恢复量，保证基础周期内总恢复量不变。 */
    public static double 计算生命恢复单次量(double 基础恢复量, long 基础间隔tick, long 当前间隔tick) {
        if (!Double.isFinite(基础恢复量) || 基础恢复量 < 0.0D
                || 基础间隔tick < 1L || 当前间隔tick < 1L) {
            throw new IllegalArgumentException("生命恢复单次量参数无效");
        }
        return 基础恢复量 * 当前间隔tick / (double) 基础间隔tick;
    }

    /** 使用服务端配置计算强化进度；每次强化只增加配置的百分比份额。 */
    public static double 计算生命恢复(double 最高DPS, int 强化次数) {
        if (强化次数 < 0) throw new IllegalArgumentException("强化次数不能为负数");
        double 进度 = 强化次数 * 适应配置.获取每次适应强化百分比();
        return 计算生命恢复(最高DPS, 进度, 适应配置.获取生命恢复最大倍率());
    }
}