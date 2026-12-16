package com.v2t.puellamagi.core.event.adaptation;

import com.v2t.puellamagi.api.adaptation.适应证据描述;
import com.v2t.puellamagi.core.config.适应配置;
import com.v2t.puellamagi.system.adaptation.临界保护状态;
import com.v2t.puellamagi.system.adaptation.适应管理器;
import com.v2t.puellamagi.system.adaptation.evidence.伤害事实提取器;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerPlayer;
import com.v2t.puellamagi.core.event.护甲结算前事件;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** 临界保护事件：最终伤害仍然致死且已适应对应现象时，激活死亡缓冲。 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class 临界保护事件 {
    private 临界保护事件() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void 激活临界保护(护甲结算前事件 event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer 玩家)) return;

        float 伤害后生命 = 玩家.getHealth() - event.getAmount();
        if (伤害后生命 > 0.0F) return;

        if (!适应管理器.生命恢复是否满级(玩家)) return;

        适应证据描述 证据 = 伤害事实提取器.提取(event.getSource());
        if (!适应管理器.是否完全适应伤害来源(玩家, 证据)) return;

        long 保护持续tick = 适应配置.获取临界保护持续tick();
        临界保护状态.激活保护(玩家, 保护持续tick);
    }
}
