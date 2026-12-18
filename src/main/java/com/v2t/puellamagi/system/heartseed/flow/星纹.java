package com.v2t.puellamagi.system.heartseed.flow;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

/** 方向、数字、通断互相独立。相同的数字接入不同星纹时由接收者决定单位。 */
public enum 星纹 implements StringRepresentable {
    目光("look", 0, 景象::目光),
    初向("first", 1, 景象::初向),
    向上("up", 2, 景 -> new Vec3(0,1,0)),
    归身("home", 3, 景象::归身),
    原点("origin", 4, 景象::原点),
    落点("target", 5, 景象::落点),
    余势("motion", 6, 景象::余势),
    身势("stride", 7, 景象::身势),
    近物("near", 8, 景象::近物),
    波向("wave", 23, 景象::波向),

    数字("number", 12, 类别.数值, 单位.数字, 1),
    倍率("scale", 13, 类别.变化, 单位.倍, 1),
    侧转("turn", 10, 类别.变化, 单位.度, 90),
    平展("flat", 11, 类别.变化),
    均衡("unit", 14, 类别.变化),
    潜身("sneak", 16, 类别.条件),
    触壁("hit", 17, 类别.条件),
    按住("held", 21, 类别.条件),
    切换("toggle", 22, 类别.条件),
    循环("repeat", 9, 类别.条件, 单位.秒, 1),
    持续("duration", 15, 类别.条件, 单位.秒, 1),
    移星("move",18,类别.施力), 推身("push",19,类别.施力), 拂物("field",20,类别.施力);

    public enum 类别 { 取向, 变化, 条件, 数值, 施力 }
    public enum 单位 { 无, 数字, 倍, 秒, 度 }

    public record 景象(Vec3 目光, Vec3 初向, Vec3 归身, Vec3 原点, Vec3 落点,
                     Vec3 余势, Vec3 身势, Vec3 近物, Vec3 波向, long 时刻, boolean 潜行, boolean 触壁) {}

    private final String 名;
    public final int 图标;
    public final 类别 类;
    public final 单位 量纲;
    public final double 初值;
    private final java.util.function.Function<景象,Vec3> 读取;

    星纹(String 名,int 图标,java.util.function.Function<景象,Vec3> 读取) {
        this(名,图标,类别.取向,单位.无,0,读取);
    }
    星纹(String 名,int 图标,类别 类) { this(名,图标,类,单位.无,0); }
    星纹(String 名,int 图标,类别 类,单位 量纲,double 初值) { this(名,图标,类,量纲,初值,null); }
    星纹(String 名,int 图标,类别 类,单位 量纲,double 初值,java.util.function.Function<景象,Vec3> 读取) {
        this.名=名;
        this.图标=图标;
        this.类=类;
        this.量纲=量纲;
        this.初值=初值;
        this.读取=读取;
    }

    public boolean 接收数字() { return 量纲!=单位.无 && this!=数字; }
    public boolean 有入口() { return 类!=类别.取向 && this!=数字; }
    public boolean 有出口() { return 类!=类别.施力; }
    @Override public String getSerializedName() { return 名; }

    private static final Map<String,星纹> 名册 = Arrays.stream(values()).collect(Collectors.toMap(s->s.名,s->s));
    static 星纹 解析(String 名) { return 名册.get(名); }

    Vec3 求值(景象 景, Vec3 力, double 数) {
        if (读取!=null) return 读取.apply(景);
        return switch (this) {
            case 倍率 -> 力.scale(数);
            case 侧转 -> 力.yRot((float)-Math.toRadians(数 % 360));
            case 平展 -> 力.multiply(1,0,1);
            case 均衡 -> 力.normalize();
            default -> 力;
        };
    }
}
