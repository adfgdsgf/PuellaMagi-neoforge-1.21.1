package com.v2t.puellamagi.system.heartseed.cost;

import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.system.series.impl.心之种系列;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.energy.能量掌控;
import com.v2t.puellamagi.foundation.energy.转换效率;
import com.v2t.puellamagi.system.resource.出力管理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** 系列只决定共用哪些掌控记录。丝线变体、布线和环绕统一从织命读取。 */
public final class 魔力掌控 {
    public static final String 织命 = com.v2t.puellamagi.system.heartseed.织命能力.ID.getPath();
    private 魔力掌控() {}

    public static 能量掌控 读取(Player p) {
        return p.getExistingData(模组附件.掌控试用)
                .orElseGet(() -> p.getExistingData(模组附件.心之种掌控).orElse(能量掌控.默认));
    }

    public static 转换效率 效率(Player p,String key) { return 读取(p).效率(key); }

    public static 修习记录 修习(Player 玩家) {
        return 契约管理器.属于系列(玩家, 心之种系列.ID) ? 心之种成长.读取(玩家) : 修习记录.空;
    }

    public static 施法计量 基础计量(Player 玩家) {
        return new 施法计量(读取(玩家).基础效率(), 施法计量.比例(修习(玩家).掌握(心之种成长.通用)));
    }

    public static 施法计量 计量(Player 玩家, String 专项) {
        return 施法计量.计算(效率(玩家, 专项), 修习(玩家), 专项);
    }

    public static 施法计量 织命计量(转换效率 效率, 修习记录 记录) {
        return 施法计量.计算(效率, 记录, 织命);
    }

    public static void 试用(ServerPlayer p,能量掌控 profile) {
        p.setData(模组附件.掌控试用,profile);
        更新(p);
    }

    public static void 保存(ServerPlayer p,能量掌控 profile) {
        p.setData(模组附件.心之种掌控,profile);
        还原(p);
    }

    public static void 还原(ServerPlayer p) {
        p.removeData(模组附件.掌控试用);
        更新(p);
    }

    public static void 更新(ServerPlayer p) {
        if (!p.hasData(模组附件.出力分配表)) return;
        出力管理器.分配(p).重新计量();
        出力管理器.更新(p);
        if (p.hasData(模组附件.强化显现)) com.v2t.puellamagi.system.heartseed.基础技能.身体强化.刷新强化(p);
    }
}
