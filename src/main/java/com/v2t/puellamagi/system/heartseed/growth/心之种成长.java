package com.v2t.puellamagi.system.heartseed.growth;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.config.通用资源配置;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.foundation.growth.修习过程;
import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.system.heartseed.魔力身;
import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.series.impl.心之种系列;
import com.v2t.puellamagi.常量;
import net.minecraft.SharedConstants;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.IdentityHashMap;
import java.util.Map;

/** 只为已经产生负荷的玩家建立短期结算。能力负责说明参与了什么，系列负责成长归属。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 心之种成长 {
    public static final String 储量 = "reserve", 出力 = "output", 通用 = "control";
    private final Map<ServerPlayer, 修习过程> 待算 = new IdentityHashMap<>();

    public static 修习记录 读取(Player 玩家) {
        return 玩家.getExistingData(模组附件.心之种修习).orElse(修习记录.空);
    }

    /** 只接受当前实际生效的作用。管理员试用、免耗、创造和空转都不改变档案。 */
    public static 修习过程 受载(ServerPlayer 玩家) {
        if (心之种配置.修习速度.get() == 0 || 玩家.hasData(模组附件.掌控试用)
                || !魔力身.生效中(玩家) || 玩家.isDeadOrDying()
                || 资源管理器.是否豁免资源消耗(玩家, 魔力值.ID)) return null;
        var 结算 = 玩家.server.overworld().getData(模组附件.成长结算);
        return 结算.待算.computeIfAbsent(玩家, 主体 -> new 修习过程(读取(主体)));
    }

    /** 以配置的基础规模作参照，避免容量随成长变化后又反过来抬高自己的负荷。 */
    public record 负荷(double 魔力, double 功率) {
        public static 负荷 计算(double 魔耗, double 占用) {
            return new 负荷(魔耗 / 通用资源配置.获取魔力值上限(), 占用 / 通用资源配置.出力上限.get());
        }
        public double 调动() { return Math.hypot(魔力, 功率); }

        public void 提交基础(修习过程 过程, String 来源) {
            过程.调动(储量, 来源, 魔力);
            过程.调动(出力, 来源, 功率);
            过程.调动(通用, 来源, 调动());
        }
        public void 提交(修习过程 过程, String 专项, String 来源) {
            提交基础(过程, 来源);
            过程.调动(专项, 来源, 调动());
        }
    }

    // 基准控制靠近当前负荷的快慢。只有本刻实际承担负荷的通道参与计算。
    private static final int 标准修习刻数 = 10 * 60 * SharedConstants.TICKS_PER_SECOND;

    private static void 推进(修习过程 过程) {
        过程.推进(心之种配置.修习速度.get() / 标准修习刻数);
    }

    /** 不论同时出现多少条线，每个通道每刻只前进一次。出力变化不改写存续物体的物性。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void 刻末(ServerTickEvent.Post 事件) {
        var 世界 = 事件.getServer().overworld();
        if (!世界.hasData(模组附件.成长结算)) return;
        var 结算 = 世界.getData(模组附件.成长结算);
        结算.待算.entrySet().removeIf(条目 -> {
            var 玩家 = 条目.getKey();
            if (玩家.isRemoved()) return true;
            var 过程 = 条目.getValue();
            boolean 结束 = !过程.有输入();
            if (!结束) 推进(过程);
            if (结束 || 玩家.tickCount % SharedConstants.TICKS_PER_SECOND == 0) 发布(玩家, 过程);
            return 结束;
        });
        if (结算.待算.isEmpty()) 世界.removeData(模组附件.成长结算);
    }

    /** 换身、换契约或玩家实体被替换前，结清上次发布后已承受的负荷。 */
    public static void 结清(ServerPlayer 玩家) {
        var 世界 = 玩家.server.overworld();
        if (!世界.hasData(模组附件.成长结算)) return;
        var 过程 = 世界.getData(模组附件.成长结算).待算.remove(玩家);
        if (过程 == null) return;
        推进(过程);
        发布(玩家, 过程);
    }

    @SubscribeEvent
    public static void 下线(PlayerEvent.PlayerLoggedOutEvent 事件) {
        if (事件.getEntity() instanceof ServerPlayer 玩家) 结清(玩家);
    }

    private static void 发布(ServerPlayer 玩家, 修习过程 过程) {
        if (!过程.有变化()) return;
        玩家.setData(模组附件.心之种修习, 过程.发布());
        if (!契约管理器.属于系列(玩家, 心之种系列.ID)) return;
        资源管理器.确保资源就绪(玩家, 魔力值.ID);
        资源管理器.确保资源就绪(玩家, 出力占用.ID);
        魔力掌控.更新(玩家);
        资源管理器.同步(玩家);
    }
}
