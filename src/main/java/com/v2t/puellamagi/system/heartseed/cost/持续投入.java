package com.v2t.puellamagi.system.heartseed.cost;

import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.resource.出力管理器;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.resource.资源管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/** 每个运用实例拥有一份。预付一秒，追加投入只补差额，改变形态不重置结算时钟。 */
public final class 持续投入 {
    private static final int 结算周期 = net.minecraft.SharedConstants.TICKS_PER_SECOND;
    private final ResourceLocation 来源;
    private final String 专项;
    private long 到期;
    private float 已付;

    public 持续投入(ResourceLocation id, String key) {
        来源 = id;
        专项 = key;
    }

    private int 占用(ServerPlayer p, int net) { return 魔力掌控.效率(p,专项).所需出力(net); }
    private float 消耗(ServerPlayer p, float net) { return (float)魔力掌控.效率(p,专项).所需总量(net); }

    private float 应付(float rate, boolean renew) {
        return renew ? rate : Math.max(0, rate - 已付);
    }

    public boolean 可调整(ServerPlayer p, int output, float rate) {
        var table = 出力管理器.分配(p);
        long now = p.level().getGameTime();
        return table.可容纳(来源, 占用(p,output), 出力管理器.上限(p), now)
                && 资源管理器.是否足够(p, 魔力值.ID, 应付(消耗(p,rate), !table.已占用(来源) || now >= 到期));
    }

    public Optional<Component> 调整(ServerPlayer p, int output, float rate, Runnable revoke) {
        var table = 出力管理器.分配(p);
        long now = p.level().getGameTime();
        float limit = 出力管理器.上限(p);
        if (!table.可容纳(来源, 占用(p,output), limit, now))
            return Optional.of(Component.translatable("heart.output_low"));
        boolean renew = !table.已占用(来源) || now >= 到期;
        rate = 消耗(p,rate);
        float extra = 应付(rate, renew);
        if (!资源管理器.尝试消耗(p, 魔力值.ID, extra, () -> table.调整(来源, () -> 占用(p,output), limit, now, revoke)))
            return Optional.of(Component.translatable("heart.mana_low"));
        if (资源管理器.是否豁免资源消耗(p,魔力值.ID)) return Optional.empty();
        if (renew) 到期 = now + 结算周期;
        已付 = renew ? rate : Math.max(已付, rate);
        return Optional.empty();
    }

    public boolean 维持(ServerPlayer p, float rate) {
        long now = p.level().getGameTime();
        if (now < 到期 || 资源管理器.是否豁免资源消耗(p,魔力值.ID)) return true;
        rate = 消耗(p,rate);
        if (!资源管理器.尝试消耗(p, 魔力值.ID, rate)) return false;
        到期 = now + 结算周期;
        已付 = rate;
        return true;
    }

    public void 释放(ServerPlayer p) {
        if (p.hasData(ModCapabilities.出力分配表)) 出力管理器.分配(p).释放(来源);
    }
}
