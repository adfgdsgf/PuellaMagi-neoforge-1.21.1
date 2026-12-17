package com.v2t.puellamagi.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 所有费用与战斗数值由服务端读取。持续技能开启时预付第一秒。 */
public final class 心之种配置 {
    private 心之种配置() {}
    private static final ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

    public record 费用(ModConfigSpec.IntValue 出力, ModConfigSpec.DoubleValue 魔力, ModConfigSpec.IntValue 冷却) {}

    private static 费用 技能(String key, String name, int power, double mana, int cooldown) {
        builder.comment(name).push(key);
        var cost = new 费用(builder.comment("出力，按投入档位倍增").defineInRange("output", power, 1, 100000),
                数值("mana", "魔力消耗，切换技能每秒结算，按投入档位倍增", mana),
                builder.comment("冷却时间（游戏刻）").defineInRange("cooldownTicks", cooldown, 0, 12000));
        builder.pop();
        return cost;
    }

    private static ModConfigSpec.DoubleValue 数值(String key, String help, double value) {
        return builder.comment(help).defineInRange(key, value, 0.0, 10000.0);
    }

    public static final 费用 飞行 = 技能("flight", "飞行", 20, 1, 4);
    public static final 费用 强化 = 技能("enhancement", "身体强化（每档）", 12, 1, 6);
    public static final 费用 放出 = 技能("burst", "魔力放出（每档）", 18, 3, 10);
    public static final 费用 感知 = 技能("sense", "魔力感知", 15, 1, 10);
    public static final ModConfigSpec.IntValue 档数 = builder.comment("可调投入技能的档位数").defineInRange("levels", 4, 1, 12);
    public static final ModConfigSpec.DoubleValue 速度 = 数值("speed", "强化每档增加的移动速度比例", .10);
    public static final ModConfigSpec.DoubleValue 攻击 = 数值("attack", "强化每档增加的攻击力", 2);
    public static final ModConfigSpec.DoubleValue 护甲 = 数值("armor", "强化每档增加的护甲", 2);
    public static final ModConfigSpec.DoubleValue 跳跃 = 数值("jump", "强化每档增加的跳跃力度比例", .12);
    public static final ModConfigSpec.DoubleValue 威力 = 数值("damage", "放出每档的伤害", 5);
    public static final ModConfigSpec.DoubleValue 弹速 = builder.comment("魔力弹每刻飞行距离（格）").defineInRange("boltSpeed", 3.2, 0.5, 16.0);
    public static final ModConfigSpec.IntValue 射程 = builder.comment("魔力放出距离（格）").defineInRange("range", 32, 1, 128);
    public static final ModConfigSpec.IntValue 半径 = builder.comment("魔力感知半径（格）").defineInRange("radius", 24, 1, 96);
    public static final ModConfigSpec.DoubleValue 修复速度 = 数值("healing", "魔力身每秒修复的生命值", 4);
    public static final ModConfigSpec.DoubleValue 修复耗魔 = 数值("repairCost", "每恢复一点生命消耗的魔力", 2);
    public static final ModConfigSpec.DoubleValue 本相耐久 = builder.comment("本相完整时可承受的直接伤害").defineInRange("essence", 20.0, 1.0, 10000.0);
    public static final ModConfigSpec SPEC = builder.build();
}
