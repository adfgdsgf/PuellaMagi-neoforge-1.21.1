package com.v2t.puellamagi.system.heartseed.flow;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.Vec3;

/** 所有支路传递同一种有方向的量。星纹只读这一刻的快照，落到世界由施放端统一处理。 */
public enum 星纹 implements StringRepresentable {
    目光("look", 类别.取向, (景, 力) -> 景.目光),
    初向("first", 类别.取向, (景, 力) -> 景.初向),
    向上("up", 类别.取向, (景, 力) -> new Vec3(0, 1, 0)),
    归身("home", 类别.取向, (景, 力) -> 景.归身),
    原点("origin", 类别.取向, (景, 力) -> 景.原点),
    落点("target", 类别.取向, (景, 力) -> 景.落点),
    余势("motion", 类别.取向, (景, 力) -> 景.余势),
    身势("stride", 类别.取向, (景, 力) -> 景.身势),
    近物("near", 类别.取向, (景, 力) -> 景.近物),
    反向("reverse", 类别.变化, (景, 力) -> 力.reverse()),
    侧转("turn", 类别.变化, (景, 力) -> new Vec3(-力.z, 力.y, 力.x)),
    平展("flat", 类别.变化, (景, 力) -> 力.multiply(1, 0, 1)),
    倍增("double", 类别.变化, (景, 力) -> 力.scale(2)),
    减半("half", 类别.变化, (景, 力) -> 力.scale(.5)),
    均衡("unit", 类别.变化, (景, 力) -> 力.normalize()),
    节拍("beat", 类别.变化, (景, 力) -> 景.时刻 % 20 < 10 ? 力 : Vec3.ZERO),
    潜身("sneak", 类别.变化, (景, 力) -> 景.潜行 ? 力 : Vec3.ZERO),
    触壁("hit", 类别.变化, (景, 力) -> 景.触壁 ? 力 : Vec3.ZERO),
    移星("move"), 推身("push"), 拂物("field");

    public enum 类别 { 取向, 变化, 施力 }

    public record 景象(Vec3 目光, Vec3 初向, Vec3 归身, Vec3 原点, Vec3 落点,
                     Vec3 余势, Vec3 身势, Vec3 近物, long 时刻, boolean 潜行, boolean 触壁) {}

    private interface 运算 { Vec3 求值(景象 景, Vec3 力); }
    private final String 名;
    public final 类别 类;
    private final 运算 作用;

    星纹(String 名, 类别 类, 运算 作用) {
        this.名 = 名;
        this.类 = 类;
        this.作用 = 作用;
    }

    星纹(String 名) { this(名, 类别.施力, (景, 力) -> 力); }

    @Override public String getSerializedName() { return 名; }
    Vec3 求值(景象 景, Vec3 力) { return 作用.求值(景, 力); }
}
