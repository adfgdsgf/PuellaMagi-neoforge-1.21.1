package com.v2t.puellamagi.system.heartseed.cost;

import com.v2t.puellamagi.core.registry.ModCapabilities;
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
        return p.getExistingData(ModCapabilities.掌控试用)
                .orElseGet(() -> p.getExistingData(ModCapabilities.心之种掌控).orElse(能量掌控.默认));
    }

    public static 转换效率 效率(Player p,String key) { return 读取(p).效率(key); }

    public static void 试用(ServerPlayer p,能量掌控 profile) {
        p.setData(ModCapabilities.掌控试用,profile);
        更新(p);
    }

    public static void 保存(ServerPlayer p,能量掌控 profile) {
        p.setData(ModCapabilities.心之种掌控,profile);
        还原(p);
    }

    public static void 还原(ServerPlayer p) {
        p.removeData(ModCapabilities.掌控试用);
        更新(p);
    }

    private static void 更新(ServerPlayer p) {
        if (!p.hasData(ModCapabilities.出力分配表)) return;
        出力管理器.分配(p).重新计量();
        出力管理器.更新(p);
    }
}
