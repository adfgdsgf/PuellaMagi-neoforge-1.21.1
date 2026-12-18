package com.v2t.puellamagi.system.destruction;

import com.v2t.puellamagi.core.network.packets.s2c.切割死亡确认包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import com.v2t.puellamagi.常量;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** 记录已获准的死亡，并为切割致死的玩家保留原版追踪。模型生成不依赖观看状态。 */
@EventBusSubscriber(modid=常量.MOD_ID)
public final class 身体死亡 {
    private 身体死亡() {}

    /** 玩家和普通生物均在死亡获准后结算掉落。取消战利品不撤销死亡。
     * 首刀致死时，切面要等 hurt 返回后才会写入。 */
    @SubscribeEvent(receiveCanceled=true)
    public static void 记录死亡(LivingDropsEvent event) {
        var body=event.getEntity();
        if (body.level().isClientSide()) return;
        boolean 切割致死=event.getSource() instanceof 结构损伤;
        if (!切割致死 && !body.hasData(模组附件.残缺能力)) return;
        body.getData(模组附件.残缺能力).获取残缺数据().记录死亡(切割致死);
        if (切割致死 && body instanceof ServerPlayer player)
            网络工具.发送给玩家(player,new 切割死亡确认包(player.getId()));
    }

    /** 保持死者的实体追踪，避免原版提前停止向死者同步周围的物体。 */
    public static final java.time.Duration 观察时长=java.time.Duration.ofSeconds(2);
    public static final int 观察刻数=(int)观察时长.toSeconds()*net.minecraft.SharedConstants.TICKS_PER_SECOND;

    public static int 移除时刻(net.minecraft.world.entity.LivingEntity body,int vanilla) {
        if (body instanceof ServerPlayer player && player.hasData(模组附件.残缺能力)
                && player.getData(模组附件.残缺能力).获取残缺数据().切割致死())
            return Math.max(vanilla,观察刻数);
        return vanilla;
    }
}
