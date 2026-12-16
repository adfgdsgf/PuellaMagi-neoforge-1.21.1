package com.v2t.puellamagi.core.event.adaptation;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.api.adaptation.适应证据描述;
import com.v2t.puellamagi.api.adaptation.适应事实键;
import com.v2t.puellamagi.system.adaptation.适应管理器;
import com.v2t.puellamagi.system.adaptation.content.explosion.爆炸适应内容;
import com.v2t.puellamagi.system.adaptation.evidence.伤害事实提取器;
import com.v2t.puellamagi.system.adaptation.evidence.伤害适应证据;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import com.v2t.puellamagi.core.event.护甲结算前事件;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** 爆炸适应的伤害判定与事实提交。 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class 爆炸适应事件 {
    private static final ResourceLocation 爆炸现象 = 爆炸适应内容.现象ID;

    private 爆炸适应事件() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 爆炸伤害拦截(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide
                || !(event.getEntity() instanceof ServerPlayer 玩家)
                || !event.getSource().is(DamageTypeTags.IS_EXPLOSION)
                || !适应管理器.是否开启(玩家)) return;

        提交爆炸证据(玩家, event.getSource(), event.getAmount());
        if (爆炸适应内容.爆炸伤害是否无效(玩家)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void 爆炸伤害衰减(护甲结算前事件 event) {
        if (event.isCanceled() || event.getEntity().level().isClientSide
                || !(event.getEntity() instanceof ServerPlayer 玩家)
                || !event.getSource().is(DamageTypeTags.IS_EXPLOSION)
                || !适应管理器.是否开启(玩家)) return;

        适应管理器.获取状态(玩家, 爆炸现象)
                .ifPresent(状态 -> event.setAmount(
                        爆炸适应内容.计算爆炸伤害(玩家, 状态, event.getAmount())));
    }

    private static void 提交爆炸证据(ServerPlayer 玩家,
                                    net.minecraft.world.damagesource.DamageSource 来源,
                                    float 伤害量) {
        适应证据描述 基础描述 = 伤害事实提取器.提取(来源);
        CompoundTag 数据 = 基础描述.数据();
        数据.putFloat(适应事实键.数据_事件伤害量, 伤害量);
        java.util.Set<ResourceLocation> 后果 = new java.util.LinkedHashSet<>(基础描述.后果());
        后果.add(适应事实键.后果_强制位移);
        适应管理器.遭遇(玩家, new 伤害适应证据(new 适应证据描述(
                后果, 基础描述.来源(), 基础描述.附加特征(), 数据)));
    }
}
