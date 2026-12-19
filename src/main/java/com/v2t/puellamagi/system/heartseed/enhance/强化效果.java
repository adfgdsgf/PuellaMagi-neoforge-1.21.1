package com.v2t.puellamagi.system.heartseed.enhance;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.series.impl.心之种系列;
import net.minecraft.world.entity.player.Player;

import static com.v2t.puellamagi.system.heartseed.enhance.强化分配.部位.*;

/** 主动增幅与受击防护共用一次分配。防护只在命中时结算，不能把局部护甲挂到全身属性上。 */
public record 强化效果(增益 攻击, 增益 移速, 增益 护甲, 增益 韧性, double 抵御) {
    public record 增益(double 固定, double 比例) {
        public double 增量(double 原值) { return 固定 + 原值 * 比例; }
        private static 增益 分配(double 强度, double 固定, double 比例) {
            return new 增益(强度 * 固定, 强度 * 比例);
        }
    }

    public static double 成长(Player 玩家) {
        var 系列 = 心之种系列.INSTANCE;
        return Math.sqrt(系列.容量倍率(玩家, 魔力值.ID) * 系列.容量倍率(玩家, 出力占用.ID));
    }

    public static 强化效果 计算(Player 玩家, 强化状态 状态) {
        double 成长 = 成长(玩家);
        double 强度 = 状态.投入() * 状态.分配().集中度() * 成长;
        double 臂 = 状态.强度(双臂) * 成长;
        double 腿 = 状态.强度(双腿) * 成长;
        return new 强化效果(
                增益.分配(臂, 心之种配置.攻击.get(), 心之种配置.攻击比例.get()),
                增益.分配(腿, 心之种配置.速度基础.get(), 心之种配置.速度.get()),
                增益.分配(强度, 心之种配置.护甲.get(), 心之种配置.护甲比例.get()),
                增益.分配(强度, 心之种配置.韧性.get(), 心之种配置.韧性比例.get()),
                强度 * 心之种配置.抵御.get());
    }
}
