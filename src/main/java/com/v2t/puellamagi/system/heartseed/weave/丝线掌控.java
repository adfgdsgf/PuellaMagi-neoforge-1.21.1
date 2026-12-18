package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.foundation.rope.张力;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.rope.绕线传动;
import com.v2t.puellamagi.foundation.rope.拦截场;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.growth.修习规律;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.foundation.growth.修习过程;
import com.v2t.puellamagi.foundation.rope.绳材;
import com.v2t.puellamagi.system.heartseed.cost.施法计量;
import com.v2t.puellamagi.system.heartseed.weave.丝线参数.项;

/** 同一份性质权重用于成形反馈与后续计价。以实际并股数计，和方案名、输入方式无关。 */
final class 丝线掌控 {
    private 丝线掌控() {}
    static final String 操线来源 = "weave/thread";
    static final String 环绕来源 = "weave/coil";
    private static final 项[] 全部 = 项.values();

    private static double 难度(丝线参数 参数, int 股数, 项 性质) {
        return switch (性质) {
            case 并股 -> 修习规律.偏离(股数);
            case 耗散 -> Math.abs(参数.值(性质)) / 10000d;
            default -> 修习规律.偏离(参数.倍率(性质));
        };
    }

    static double 需求比例(修习记录 记录, 丝线参数 参数, int 股数) {
        if (记录.各项().isEmpty()) return 1;
        double 总权重 = 0, 掌握 = 0;
        for (var 性质 : 全部) {
            double 权重 = 1 + 难度(参数, 股数, 性质);
            总权重 += 权重;
            掌握 += 权重 * 记录.掌握(性质.通道);
        }
        return 施法计量.比例(掌握 / 总权重);
    }

    static void 塑形(修习过程 过程, 丝线参数 参数, int 股数, double 调动) {
        for (var 性质 : 全部) {
            过程.承受(性质.通道, 调动 + 难度(参数, 股数, 性质));
        }
    }

    static void 展开(ServerPlayer 玩家, 丝线 状态) {
        if (状态.连接().isEmpty()) return;
        var 过程 = 心之种成长.受载(玩家);
        if (过程 == null) return;
        double 魔耗 = 0, 出力 = 0;
        for (var 连接 : 状态.连接()) {
            if (连接.已断()) continue;
            var 材料 = 连接.材料();
            int 段数 = 线材.段数(连接.维持长度());
            var 需求 = 材料.需求(修习记录.空);
            魔耗 += 需求.总量() * 段数;
            出力 += 需求.出力() * 段数;
            塑形(过程,材料.参数(),材料.股数(),心之种成长.负荷.计算(需求.总量()*段数, 需求.出力()*段数).调动());
        }
        心之种成长.负荷.计算(魔耗,出力).提交(过程,魔力掌控.织命,操线来源);
    }

    static void 环绕(ServerPlayer 玩家, 环绕运用.状态 状态) {
        if (状态.各笔().isEmpty()) return;
        var 过程 = 心之种成长.受载(玩家);
        if (过程 == null) return;
        var 需求 = 状态.需求(修习记录.空);
        var 负荷 = 心之种成长.负荷.计算(需求.总量(),需求.出力());
        负荷.提交(过程,魔力掌控.织命,环绕来源);
        // 同一幅图共用一份形态，划分笔画不会重复增加输入。
        var 材料 = 状态.各笔().getFirst().材料();
        塑形(过程,材料.参数(),材料.股数(),负荷.调动());
    }

    static void 反馈(ServerPlayer 玩家, 绳材 材料, 张力.约束 采样, double 拉力, 受载路径 路径) {
        if (拉力 <= 0 && 采样.线速() <= 0) return;
        var 过程 = 心之种成长.受载(玩家);
        if (过程 == null) return;
        double 转向 = 路径 == null ? 0 : 绕线传动.接触转角(路径, Vec3.ZERO);
        受力(过程, 材料, 拉力, 采样.伸长率(), 转向, 采样.线速());
    }

    static void 拦截(ServerPlayer 玩家, 绳材 材料, 拦截场.载荷 类别, double 分担) {
        if (!(分担 > 0)) return;
        var 过程 = 心之种成长.受载(玩家);
        if (过程 == null) return;
        if (类别 == 拦截场.载荷.承伤) {
            double 换算 = 心之种配置.承伤换算.get();
            if (换算 > 0) 受力(过程, 材料, 分担 / 换算, 0, 0, 0);
        } else {
            double 恢复 = 材料.碰撞().轻载恢复系数();
            过程.受力(项.耗散.通道, Math.log1p(分担 * (1 - 恢复 * 恢复)));
            过程.受力(项.线密度.通道, Math.log1p(分担 / 材料.抗拉刚度()));
        }
    }

    /** 取实际应力、应变与速度响应。弯折处有载荷传递才有摩擦反馈。 */
    static void 受力(修习过程 过程, 绳材 材料, double 拉力, double 伸长率, double 转向, double 线速) {
        double 应力比 = 拉力 / 材料.截面().极限拉力();
        过程.受力(项.强度.通道, 应力比);
        过程.受力(项.刚度.通道, 拉力 / 材料.抗拉刚度());
        过程.受力(项.延展.通道, 伸长率);
        过程.受力(项.摩擦.通道, 应力比 * 转向 * 材料.绕线摩擦());
        过程.受力(项.并股.通道, 应力比 * 修习规律.偏离(材料.截面().面积()));
        过程.受力(项.线密度.通道, 线速 * Math.sqrt(材料.线密度() / 材料.抗拉刚度()));
    }
}
