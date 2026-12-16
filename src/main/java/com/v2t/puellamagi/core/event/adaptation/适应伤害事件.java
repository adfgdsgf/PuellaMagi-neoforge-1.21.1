package com.v2t.puellamagi.core.event.adaptation;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.api.adaptation.适应证据描述;
import com.v2t.puellamagi.api.adaptation.适应事实键;
import com.v2t.puellamagi.system.adaptation.适应内容注册表;
import com.v2t.puellamagi.system.adaptation.适应管理器;
import com.v2t.puellamagi.system.adaptation.适应事实管理器;
import com.v2t.puellamagi.system.adaptation.evidence.伤害事实提取器;
import com.v2t.puellamagi.system.adaptation.evidence.伤害适应证据;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import com.v2t.puellamagi.core.event.护甲结算前事件;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** 把 Forge 战斗事件转换成适应证据。只采集事实，不修改伤害流程。 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class 适应伤害事件 {
    private 适应伤害事件() {}

    /** 原版在护甲、魔法和吸收结算并扣除生命后发出此事件。 */
    @SubscribeEvent
    public static void 实际扣血(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer 玩家) || !适应管理器.是否开启(玩家)) return;
        float 损失 = event.getNewDamage();
        if (!(损失 > 0) || !Float.isFinite(损失)) return;
        CompoundTag 数据 = new CompoundTag();
        数据.putFloat(适应事实键.数据_事件伤害量, 损失);
        适应管理器.遭遇(玩家, new 伤害适应证据(new 适应证据描述(
                java.util.Set.of(适应事实键.后果_实际扣血), java.util.Set.of(), java.util.Set.of(), 数据)));
    }

    /** 让其他伤害修改先完成；取消的事件不进入适应系统。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void 收集伤害证据(护甲结算前事件 event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer 玩家)) return;
        if (!适应管理器.是否开启(玩家)) return;
        适应事实管理器.记录伤害比例(玩家, event.getAmount());

        适应证据描述 基础描述 = 伤害事实提取器.提取(event.getSource());
        CompoundTag 数据 = 基础描述.数据();
        数据.putFloat(适应事实键.数据_事件伤害量, event.getAmount());

        适应证据描述 完整描述 = new 适应证据描述(
                基础描述.后果(), 基础描述.来源(), 基础描述.附加特征(), 数据);
        伤害适应证据 证据 = new 伤害适应证据(完整描述);
        if (适应内容注册表.是否由专用事件接管(证据)) return;
        适应管理器.遭遇(玩家, 证据);
    }
}
