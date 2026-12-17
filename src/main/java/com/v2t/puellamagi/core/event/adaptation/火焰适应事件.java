package com.v2t.puellamagi.core.event.adaptation;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.api.adaptation.适应事实键;
import com.v2t.puellamagi.system.adaptation.适应管理器;
import com.v2t.puellamagi.system.adaptation.content.fire.火焰伤害节律;
import com.v2t.puellamagi.system.adaptation.content.fire.燃烧时间消耗;
import com.v2t.puellamagi.system.adaptation.evidence.伤害事实提取器;
import com.v2t.puellamagi.system.adaptation.content.fire.火焰适应内容;
import com.v2t.puellamagi.system.adaptation.evidence.伤害适应证据;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import com.v2t.puellamagi.core.event.护甲结算前事件;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 火焰适应的伤害判定与燃烧状态不变式。 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class 火焰适应事件 {
    private static final ResourceLocation 火焰现象 = ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "fire");
    private static final Map<UUID, Map<ResourceLocation, 火焰伤害节律>> 伤害节律 = new HashMap<>();

    private static final Map<UUID, 燃烧时间消耗> 燃烧消耗 = new HashMap<>();
    private static final Map<UUID, Boolean> 客户端遮罩状态 = new HashMap<>();

    private 火焰适应事件() {}

    /** 清理玩家离线、关闭适应或服务器结束后的运行态，不影响成长存档。 */
    public static void 清理玩家运行态(UUID 玩家ID) {
        伤害节律.remove(玩家ID);
        燃烧消耗.remove(玩家ID);
        客户端遮罩状态.remove(玩家ID);
    }

    public static void 清理全部运行态() {
        伤害节律.clear();
        燃烧消耗.clear();
        客户端遮罩状态.clear();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 火焰伤害拦截(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide
                || !(event.getEntity() instanceof ServerPlayer 玩家)
                || !event.getSource().is(DamageTypeTags.IS_FIRE)
                || !适应管理器.是否开启(玩家)) return;

        var 类型 = event.getSource().typeHolder().unwrapKey().orElseThrow().location();
        var 节律 = 伤害节律.computeIfAbsent(玩家.getUUID(), k -> new HashMap<>()).computeIfAbsent(类型, k -> new 火焰伤害节律());
        var 旧状态 = 适应管理器.获取状态(玩家, 火焰现象);
        double 伤害进度 = 旧状态.map(火焰适应内容::获取火焰伤害进度).orElse(0.0D);
        boolean 将被拦截 = (旧状态.isPresent() && 火焰适应内容.火焰伤害是否无效(玩家))
                || 节律.应拦截(玩家.level().getGameTime(), 伤害进度);

        // 无现象记录时也必须提交遭遇；遭遇会创建记录并启动第一条火焰路线。
        var 描述 = 伤害事实提取器.提取(event.getSource());
        CompoundTag 数据 = 描述.数据();
        数据.putFloat(适应事实键.数据_事件伤害量, event.getAmount());
        适应管理器.遭遇(玩家, new 伤害适应证据(new com.v2t.puellamagi.api.adaptation.适应证据描述(
                描述.后果(), 描述.来源(), 描述.附加特征(), 数据)));

        if (将被拦截) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void 火焰单次伤害减免(护甲结算前事件 event) {
        if (event.isCanceled() || event.getEntity().level().isClientSide
                || !(event.getEntity() instanceof ServerPlayer 玩家)
                || !event.getSource().is(DamageTypeTags.IS_FIRE)
                || !适应管理器.是否开启(玩家)) return;
        var 状态 = 适应管理器.获取状态(玩家, 火焰现象);
        if (状态.isEmpty()) return;
        var 类型 = event.getSource().typeHolder().unwrapKey().orElseThrow().location();
        if (event.getAmount() > 0) 伤害节律.computeIfAbsent(玩家.getUUID(), k -> new HashMap<>()).computeIfAbsent(类型, k -> new 火焰伤害节律()).记录实际命中(玩家.level().getGameTime());
        event.setAmount(火焰适应内容.计算火焰伤害(玩家, 状态.get(), event.getAmount()));
    }

    @SubscribeEvent
    public static void 玩家燃烧时间(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer 玩家)) return;
        UUID 玩家ID = 玩家.getUUID();
        var 状态 = 适应管理器.获取状态(玩家, 火焰现象)
                .filter(快照 -> 适应管理器.是否开启(玩家));
        if (状态.isEmpty()) {
            同步火焰遮罩状态(玩家, false);
            伤害节律.remove(玩家ID);
            燃烧消耗.remove(玩家ID);
            return;
        }

        同步火焰遮罩状态(玩家, 火焰适应内容.燃烧时间是否归零(状态.get()));
        int 处理后燃烧tick = 火焰适应内容.处理燃烧状态(
                玩家, 状态.get(), 燃烧消耗.computeIfAbsent(玩家ID, k -> new 燃烧时间消耗()));
        if (处理后燃烧tick <= 0) 燃烧消耗.remove(玩家ID);
    }

    private static void 同步火焰遮罩状态(ServerPlayer 玩家, boolean 隐藏) {
        Boolean 旧值 = 客户端遮罩状态.put(玩家.getUUID(), 隐藏);
        if (旧值 == null || 旧值 != 隐藏) {
            com.v2t.puellamagi.foundation.network.网络工具.发送给玩家(
                    玩家, new com.v2t.puellamagi.core.network.packets.s2c.火焰遮罩状态包(隐藏));
        }
    }
}
