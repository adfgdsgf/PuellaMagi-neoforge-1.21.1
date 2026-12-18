package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.core.event.核心事件;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.ability.能力管理器;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.heartseed.meditation.灵思;
import com.v2t.puellamagi.system.resource.出力管理器;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.本相;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.skill.技能条目;
import com.v2t.puellamagi.system.transformation.变身管理器;
import net.minecraft.server.level.ServerPlayer;
import java.util.HashSet;

/** 开华阶段只有变身数据一处存储。自然开华和管理命令共用同一条状态转换路径。 */
public final class 开华管理器 {
    private 开华管理器() {}

    public static void 同步本相资源(ServerPlayer 玩家) {
        if (开华阶段.当前(玩家).已构建本相()) 资源管理器.确保资源就绪(玩家, 本相.ID);
        else 资源管理器.获取资源池(玩家).ifPresent(池 -> 池.移除资源(本相.ID));
    }

    public static void 移除失效绑定(ServerPlayer 玩家) {
        var 栏 = 玩家.getData(模组附件.技能能力);
        var 授权 = new HashSet<>(技能条目.可装备(玩家));
        boolean 修改 = false;
        for (var 预设 : 栏.获取所有预设()) {
            for (var 槽 : 预设.获取槽位列表()) {
                if (!槽.是否为空() && !授权.contains(槽.获取技能ID())) {
                    槽.清空();
                    修改 = true;
                }
            }
        }
        if (修改) 核心事件.同步技能能力(玩家);
    }

    public static boolean 切换(ServerPlayer 玩家, 开华阶段 目标) {
        if (!魔力身.生效中(玩家) || 玩家.isDeadOrDying()) return false;
        var 原阶段 = 开华阶段.当前(玩家);
        if (原阶段 == 目标) return false;
        灵思.结束(玩家);
        心之种成长.结清(玩家);
        if (原阶段.已构建本相() && !目标.已构建本相()) 魔力身.解除(玩家);
        玩家.getData(模组附件.变身能力).设置当前阶段索引(目标.ordinal());
        同步本相资源(玩家);
        资源管理器.确保资源就绪(玩家, 魔力值.ID);
        资源管理器.确保资源就绪(玩家, 出力占用.ID);
        if (!原阶段.已构建本相() && 目标.已构建本相()) 魔力身.变身(玩家);
        能力管理器.恢复已变身能力(玩家);
        出力管理器.更新(玩家);
        变身管理器.同步变身数据(玩家);
        if (目标.compareTo(原阶段) < 0) 移除失效绑定(玩家);
        资源管理器.同步(玩家);
        return true;
    }
}
