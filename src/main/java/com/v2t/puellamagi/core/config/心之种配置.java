package com.v2t.puellamagi.core.config;

import com.v2t.puellamagi.foundation.energy.能量流率;
import net.neoforged.neoforge.common.ModConfigSpec;

/** 所有费用与战斗数值由服务端读取。持续技能开启时预付第一秒。 */
public final class 心之种配置 {
    private 心之种配置() {}
    private static final ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

    private static final ModConfigSpec.DoubleValue 出力换算 = builder
            .translation("config.puellamagi.heartSeed.outputPerMana")
            .comment("每秒消耗 1 点魔力对应的出力。值越大，同样出力消耗的魔力越少。")
            .defineInRange("outputPerMana", 16.0, 0.01, 100000.0);

    public static 能量流率 魔力流率() { return new 能量流率(出力换算.get()); }

    public record 费用(ModConfigSpec.IntValue 出力) {}

    private static 费用 技能(String key, String name, int power) {
        return 技能(key, name, power, "output");
    }

    private static 费用 技能(String key, String name, int power, String 出力键) {
        builder.comment(name).push(key);
        var cost = new 费用(builder.comment("每档出力。每秒耗魔由出力和实际供能时间推导。")
                .defineInRange(出力键, power, 1, 100000));
        builder.pop();
        return cost;
    }

    private static ModConfigSpec.DoubleValue 数值(String key, String help, double value) {
        return builder.comment(help).defineInRange(key, value, 0.0, 10000.0);
    }

    public static final ModConfigSpec.DoubleValue 修习速度 = builder
            .translation("config.puellamagi.heartSeed.practiceSpeed")
            .comment("实际运用能力时的修习速度。1 为正常，2 为两倍，0 暂停修习并保留已有成果。")
            .defineInRange("practiceSpeed", 1.0, 0.0, 12000.0);
    public static final 费用 飞行 = 技能("flight", "飞行", 20);
    static { builder.push("flightControl"); }
    public static final ModConfigSpec.DoubleValue 单位推力 = builder.translation("config.puellamagi.heartSeed.impulsePerOutput")
            .comment("每点用于推动的魔力出力每刻提供的冲量，含自身托举和魔力团操纵。")
            .defineInRange("impulsePerOutput", .011, 0.0, 1.0);
    public static final ModConfigSpec.DoubleValue 普通推进 = builder.translation("config.puellamagi.heartSeed.cruiseShare")
            .comment("普通飞行时，托举后用于推进的比例，余下用于制动和转向。")
            .defineInRange("cruiseShare", .25, 0.0, 1.0);
    public static final ModConfigSpec.DoubleValue 疾跑推进 = builder.translation("config.puellamagi.heartSeed.sprintShare")
            .comment("疾跑飞行时，托举后用于推进的比例。")
            .defineInRange("sprintShare", .65, 0.0, 1.0);
    static { builder.pop(); }
    public static final 费用 强化 = 技能("enhancement", "身体强化（每档）", 12);
    public static final 费用 放出 = 技能("burst", "魔力放出（每档）", 40, "peakOutput");
    static { builder.push("manaFlow"); }
    public static final ModConfigSpec.IntValue 操纵驱动出力 = builder
            .comment("魔力团运动与承托的驱动出力，决定推力与受载计量。")
            .defineInRange("output",24,1,100000);
    public static final ModConfigSpec.DoubleValue 魔力团维持出力 = builder
            .comment("每团占用的出力。每团及每格延展各消耗一份由此换算的维持魔力，延展不增加出力占用。")
            .defineInRange("maintenanceOutput",1.0,0.01,100000.0);
    public static final ModConfigSpec.DoubleValue 操纵范围 = builder.comment("魔力初始放置、选取与引导的距离（格），不限制已放置段的长度").defineInRange("range",32.,1.,128.);
    public static final ModConfigSpec.DoubleValue 点约束半径 = builder.comment("点放约束从多远开始牵引（格）。只影响牵引，不扩大碰撞或其他作用。")
            .defineInRange("pointConstraintRadius",3.,0.,32.);
    public static final ModConfigSpec.DoubleValue 操纵速度 = builder.comment("引导与发射时每刻可达到的最高速度（格）").defineInRange("speed",2.,.1,8.);
    static { builder.pop(); }
    public static final 费用 感知 = 技能("sense", "魔力感知", 15);
    public static final ModConfigSpec.IntValue 档数 = builder.comment("可调投入技能的档位数").defineInRange("levels", 4, 1, 12);
    public static final ModConfigSpec.DoubleValue 速度 = 数值("speed", "强化每档增加的移动速度比例", .10);
    public static final ModConfigSpec.DoubleValue 攻击 = 数值("attack", "强化每档增加的攻击力", 2);
    public static final ModConfigSpec.DoubleValue 护甲 = 数值("armor", "强化每档增加的护甲", 2);
    public static final ModConfigSpec.DoubleValue 速度基础 = 数值("speedFlat", "强化每档附加的移动速度", .005);
    public static final ModConfigSpec.DoubleValue 攻击比例 = 数值("attackRatio", "强化每档增加的攻击力比例", .10);
    public static final ModConfigSpec.DoubleValue 护甲比例 = 数值("armorRatio", "强化部位每档增加的护甲比例", .10);
    public static final ModConfigSpec.DoubleValue 韧性 = 数值("toughness", "强化部位每档附加的盔甲韧性", 1);
    public static final ModConfigSpec.DoubleValue 韧性比例 = 数值("toughnessRatio", "强化部位每档增加的盔甲韧性比例", .10);
    public static final ModConfigSpec.DoubleValue 抵御 = 数值("guard", "强化部位每档在常规减伤后抵消的伤害点数", 1);
    public static final ModConfigSpec.DoubleValue 威力 = 数值("damage", "放出每档的伤害", 5);
    public static final ModConfigSpec.DoubleValue 每份武器秒数 = builder
            .comment("每份实际命中的魔力折合多少秒的武器攻击。默认以空手每秒四击为基准，设为零关闭武器联动。")
            .defineInRange("weaponSecondsPerShare", .25, 0., 10.);
    public static final double 默认放出流量 = 2.0;
    public static final ModConfigSpec.DoubleValue 放出流量 = builder
            .comment("基础出力时每档每秒持续供给的标准魔力弹份数。蓄力和光束共用。")
            .defineInRange("burstFlowPerSecond", 默认放出流量, .01, 100.);
    public static final ModConfigSpec.DoubleValue 光束射程倍率 = builder
            .comment("光束相对普通弹的基础射程倍率。")
            .defineInRange("beamRangeMultiplier",1.5,1.,4.);
    public static final ModConfigSpec.DoubleValue 光束减速比例 = builder
            .comment("被光束持续照射时降低的移动速度比例。同一目标同时受到多束照射也不叠加。")
            .defineInRange("beamSlowdown",.10,0.,1.);
    public static final ModConfigSpec.DoubleValue 光束透过率 = builder
            .comment("光束穿过一个生物后继续传播的份额，其余部分留在目标上。")
            .defineInRange("beamTransmission", .35, .01, .99);
    public static final ModConfigSpec.DoubleValue 弹速 = builder.comment("魔力弹每刻飞行距离（格）").defineInRange("boltSpeed", 3.2, 0.5, 16.0);
    public static final ModConfigSpec.IntValue 射程 = builder.comment("魔力放出距离（格）").defineInRange("range", 32, 1, 128);
    public static final ModConfigSpec.IntValue 半径 = builder.comment("魔力感知半径（格）").defineInRange("radius", 24, 1, 96);
    public static final ModConfigSpec.DoubleValue 修复速度 = 数值("healing", "魔力身每秒修复的生命值", 4);
    public static final ModConfigSpec.DoubleValue 修复耗魔 = 数值("repairCost", "每恢复一点生命消耗的魔力", 2);
    static { builder.push("weave"); }
    public static final ModConfigSpec.DoubleValue 丝线半径 = builder.comment("单股的碰撞半径（格）").defineInRange("threadRadius", .025, .005, .2);
    public static final ModConfigSpec.DoubleValue 轻载恢复系数 = builder.comment("轻微碰撞时法向速度的最大恢复比例，接近断裂时逐渐衰减").defineInRange("restitution", .75, 0, 1);
    public static final ModConfigSpec.DoubleValue 承伤换算 = builder.comment("每单位剩余拉力可承受的伤害，0 关闭伤害拦截，不影响实体碰撞").defineInRange("damagePerForce", 5.0, 0, 100);
    public static final ModConfigSpec.IntValue 每段长度 = builder.comment("每段丝线的可达距离（格）").defineInRange("length", 4, 1, 16);
    public static final ModConfigSpec.IntValue 最多段数 = builder.comment("单线允许放出的最大段数").defineInRange("segments", 4, 1, 12);
    public static final ModConfigSpec.IntValue 每段出力 = builder.comment("每段丝线持续占用的出力").defineInRange("output", 4, 1, 100000);
    public static final ModConfigSpec.DoubleValue 绕线摩擦 = builder.comment("丝线接地滑动和绕角传力使用的摩擦系数，0 关闭").defineInRange("bendFriction", .35, 0, 2);
    public static final ModConfigSpec.DoubleValue 甩动推力 = builder.comment("每股丝线满速甩动时的切向冲量").defineInRange("swingImpulse", .65, .01, 4);
    public static final ModConfigSpec.DoubleValue 摆动限速 = builder.comment("连续甩动产生的最大切向速度（格/刻）").defineInRange("swingSpeed", 2.2, .1, 8);
    public static final ModConfigSpec.DoubleValue 停摆速度 = builder.comment("目标减速到此值后，手持线恢复随行（格/刻）").defineInRange("swingRestSpeed", .12, .01, 1);
    public static final ModConfigSpec.DoubleValue 收放步长 = builder.comment("连接后每滚动一格收放的长度").defineInRange("reelStep", 1.0, .1, 4.0);
    public static final ModConfigSpec.DoubleValue 收线速度 = builder.comment("每刻收放的基准长度，连续收线可加速至牵引限速").defineInRange("reelSpeed", .24, .05, 1.0);
    public static final ModConfigSpec.DoubleValue 单股线密度 = builder.comment("每格单股丝线质量。越重，操纵传递越慢，摆动惯量越大").defineInRange("linearDensity", .04, .001, 1);
    public static final ModConfigSpec.DoubleValue 线弹性模量 = builder.comment("单股轴向弹性模量。静态拉力等于模量乘股数乘相对伸长").defineInRange("elasticModulus", .84, .01, 10.0);
    public static final ModConfigSpec.DoubleValue 丝线强度 = builder.comment("单位截面的标称承载力，按限速前的张力计算").defineInRange("tensileStrength", .8, .01, 10.0);
    public static final ModConfigSpec.DoubleValue 屈服比例 = builder.comment("开始永久伸长时的拉力占极限拉力的比例").defineInRange("yieldRatio",.8,.01,.99);
    public static final ModConfigSpec.DoubleValue 永久延展率 = builder.comment("断裂前可保留的永久伸长相对原长的比例").defineInRange("plasticStrain",.1,0,1);
    public static final ModConfigSpec.DoubleValue 切入阻力 = 数值("cutResistance","单位接触宽度所需的法向力。越高越难切入生物",30);
    public static final ModConfigSpec.DoubleValue 强化增幅 = builder.comment("每追加一档魔力投入增加的单位强度比例").defineInRange("reinforcement", .5, 0.0, 5.0);
    public static final ModConfigSpec.DoubleValue 牵引限速 = builder.comment("线方向上的最大牵引速度（格/刻）").defineInRange("pullSpeed", .72, .1, 2.0);
    public static final ModConfigSpec.DoubleValue 接触扫掠距离 = builder.comment("侧向接触的局部搜索距离（格）。超过时只检测经移动碰撞确认的行程，跳过传送").defineInRange("contactSweep", 4.0, .5, 8.0);
    public static final ModConfigSpec.BooleanValue 允许拔起 = builder.comment("是否允许主动甩动拔起普通实心方块，服从全局地形开关和方块保护").define("liftBlocks", true);
    public static final ModConfigSpec.BooleanValue 牵引破坏方块 = builder.comment("丝线牵引导致的撞击能否击碎方块，另受全局总闸和破坏权限限制。关闭时仅显示裂纹").define("impactBreakBlocks", false);
    static { builder.pop(); }
    public static final ModConfigSpec SPEC = builder.build();
}
