package com.v2t.puellamagi.system.resource;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.core.config.通用资源配置;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** 分配表拥有来源与生命周期。资源池中的数值只用来向客户端同步合计。 */
public final class 出力管理器 {
    private 出力管理器() {}
    public static 出力分配 分配(Player p) {
        var pool = p.getData(模组附件.出力分配表);
        pool.设置免耗(资源管理器.是否豁免资源消耗(p,出力占用.ID));
        return pool;
    }
    public static float 上限(Player p) {
        return 资源管理器.获取有效上限(p, 出力占用.ID);
    }

    /** 免耗角色可能没有资源池。免去支付和占用，不等于把施放强度设为零或无穷大。 */
    public static double 相对出力(Player 玩家) {
        double 基准=通用资源配置.出力上限.get();
        if(!资源管理器.是否拥有资源(玩家,出力占用.ID)) return 1;
        return 上限(玩家)/基准;
    }

    public static void 更新(ServerPlayer p) {
        if (!p.hasData(模组附件.出力分配表) || !资源管理器.是否拥有资源(p, 出力占用.ID)) return;
        var table = 分配(p);
        long now = p.level().getGameTime();
        table.收缩(上限(p), now);
        int used = table.用量(now);
        资源观测.已分配(p, used);
        if (资源管理器.获取当前值(p, 出力占用.ID) != used) {
            资源管理器.强制设置(p, 出力占用.ID, used);
            资源管理器.同步(p);
        }
    }

    public static void 清理(Player p) {
        if (!p.hasData(模组附件.出力分配表)) return;
        分配(p).清空();
        p.removeData(模组附件.出力分配表);
        if (p instanceof ServerPlayer server && 资源管理器.强制设置(server, 出力占用.ID, 0)) 资源管理器.同步(server);
    }
}
