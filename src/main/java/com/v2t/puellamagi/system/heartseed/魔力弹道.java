package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.physics.直线行程;
import com.v2t.puellamagi.foundation.magic.魔力结构;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** 两端共用同一条行程。一次发射只记录初始截面，穿透造成的损耗只作用于后续路径。 */
public record 魔力弹道(直线行程 行程, 能量截面 初始, boolean 左手) {
    public static final int 凝聚时间 = 2;
    private static final double 单位半径 = .097;

    public static 能量截面 截面(double 份量) {return new 能量截面(份量,单位半径);}
    public static final double 标准面密度 = new 能量截面(1, 单位半径).面密度();

    public 魔力弹道(Vec3 起点, Vec3 方向, double 射程, double 弹速, double 投入, boolean 左手) {
        this(new 直线行程(起点, 方向, 射程, 弹速), 截面(投入), 左手);
    }

    public static 魔力结构 离体结构(能量截面 当前) {
        return new 魔力结构(当前, 0);
    }

    public record 分支(Vec3 方向, int 权重) {
        public 分支 对准(Vec3 手,Vec3 目标) {
            var 向=目标.subtract(手).normalize();
            return 向.lengthSqr()==0?this:new 分支(向,权重);
        }
    }

    /** 只有实际作用量在这里分配。资源、冷却与修习仍属于上游的那一次放出。 */
    public static List<魔力弹道> 布置(Vec3 起点, double 射程, double 弹速, double 投入, boolean 左手,
                                    List<分支> 各支) {
        var 总截面 = 截面(投入);
        var 截面 = 总截面.分流(各支.stream().mapToInt(分支::权重).toArray());
        var 结果 = new ArrayList<魔力弹道>(各支.size());
        for (int i = 0; i < 各支.size(); i++) {
            var 行程 = new 直线行程(起点, 各支.get(i).方向(), 射程, 弹速);
            结果.add(new 魔力弹道(行程, 截面.get(i), 左手));
        }
        return List.copyOf(结果);
    }

    public Vec3 方向() { return 行程.方向(); }
    public double 射程() { return 行程.全长(); }
    public double 距离(double 年龄) { return 行程.里程(年龄 - 凝聚时间); }
    public Vec3 位置(double 里程) { return 行程.位置(里程); }
    public double 到达(double 里程) { return 凝聚时间 + 行程.耗时(里程); }
    public double 寿命() { return 到达(射程()); }
}
