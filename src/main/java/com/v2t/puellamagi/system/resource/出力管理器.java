package com.v2t.puellamagi.system.resource;

import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** 分配表拥有来源与生命周期。资源池中的数值只用来向客户端同步合计。 */
public final class 出力管理器 {
    private 出力管理器() {}
    public static 出力分配 分配(Player p) {
        var pool = p.getData(ModCapabilities.出力分配表);
        pool.设置免耗(资源管理器.是否豁免资源消耗(p,出力占用.ID));
        return pool;
    }
    public static float 上限(Player p) {
        return 资源管理器.获取有效上限(p, 出力占用.ID);
    }

    public static void 更新(ServerPlayer p) {
        if (!p.hasData(ModCapabilities.出力分配表) || !资源管理器.是否拥有资源(p, 出力占用.ID)) return;
        var table = 分配(p);
        long now = p.level().getGameTime();
        table.收缩(上限(p), now);
        int used = table.用量(now);
        if (资源管理器.获取当前值(p, 出力占用.ID) != used) {
            资源管理器.强制设置(p, 出力占用.ID, used);
            资源管理器.同步(p);
        }
    }

    public static void 清理(Player p) {
        if (!p.hasData(ModCapabilities.出力分配表)) return;
        分配(p).清空();
        p.removeData(ModCapabilities.出力分配表);
        if (p instanceof ServerPlayer server && 资源管理器.强制设置(server, 出力占用.ID, 0)) 资源管理器.同步(server);
    }
}
