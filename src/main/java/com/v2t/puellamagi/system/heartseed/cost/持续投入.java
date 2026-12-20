package com.v2t.puellamagi.system.heartseed.cost;

import com.v2t.puellamagi.foundation.energy.预付额度;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.core.registry.模组附件;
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
    private 预付额度 预付 = 预付额度.空;

    public 持续投入(ResourceLocation id, String key) {
        来源 = id;
        专项 = key;
    }

    @FunctionalInterface
    public interface 需求 {
        能量预算 计算(修习记录 成长);
    }

    private record 报价(int 占用, float 魔耗) {}

    private 报价 试算(ServerPlayer 玩家, 需求 需求) {
        var 成长 = 魔力掌控.修习(玩家);
        var 计量 = 施法计量.计算(魔力掌控.效率(玩家,专项),成长,专项);
        var 预算 = 需求.计算(成长);
        return new 报价(计量.占用(预算.出力()),计量.消耗(预算.总量()));
    }

    private boolean 续期(com.v2t.puellamagi.system.resource.出力分配 分配, long 时刻) {
        return !分配.已占用(来源) || 时刻 >= 到期;
    }

    private float 应付(float 费用, boolean 续期) {
        return 续期 ? 费用 : 预付.差额(费用);
    }

    /** 本期已经付过的额度也能继续用。沿用相同的资源豁免、转换效率和专项需求。 */
    public double 本期可用(ServerPlayer 玩家) {
        if(环境供能.接管(玩家) || 资源管理器.是否豁免资源消耗(玩家,魔力值.ID)) return Double.POSITIVE_INFINITY;
        var 计量=魔力掌控.计量(玩家,专项);
        boolean 续期=续期(出力管理器.分配(玩家),玩家.level().getGameTime());
        double 余额=资源管理器.获取当前值(玩家,魔力值.ID);
        double 可付=余额+(续期?0:预付.已付());
        return 计量.效率().可用(new 能量预算(可付,0)).总量()/计量.需求比例();
    }

    public boolean 可调整(ServerPlayer 玩家, 需求 需求) {
        if (环境供能.接管(玩家)) return true;
        var 分配 = 出力管理器.分配(玩家);
        long 时刻 = 玩家.level().getGameTime();
        var 费用 = 试算(玩家, 需求);
        return 分配.可容纳(来源, 费用.占用, 出力管理器.上限(玩家), 时刻)
                && 资源管理器.是否足够(玩家, 魔力值.ID, 应付(费用.魔耗, 续期(分配, 时刻)));
    }

    public Optional<Component> 调整(ServerPlayer 玩家, 需求 需求, Runnable 撤销) {
        if (环境供能.接管(玩家)) return Optional.empty();
        var 分配 = 出力管理器.分配(玩家);
        long 时刻 = 玩家.level().getGameTime();
        float 上限 = 出力管理器.上限(玩家);
        var 费用 = 试算(玩家, 需求);
        if (!分配.可容纳(来源, 费用.占用, 上限, 时刻))
            return Optional.of(Component.translatable("heart.output_low"));
        boolean 续期 = 续期(分配, 时刻);
        if (!资源管理器.尝试消耗(玩家, 魔力值.ID, 应付(费用.魔耗, 续期),
                () -> 分配.调整(来源, () -> 试算(玩家,需求).占用, 上限, 时刻, 撤销)))
            return Optional.of(Component.translatable("heart.mana_low"));
        if (资源管理器.是否豁免资源消耗(玩家,魔力值.ID)) return Optional.empty();
        if (续期) 到期 = 时刻 + 结算周期;
        预付 = (续期 ? 预付额度.空 : 预付).补足(费用.魔耗);
        return Optional.empty();
    }

    public boolean 维持(ServerPlayer 玩家, 需求 需求) {
        if (环境供能.接管(玩家)) return true;
        long 时刻 = 玩家.level().getGameTime();
        if (时刻 < 到期 || 资源管理器.是否豁免资源消耗(玩家,魔力值.ID)) return true;
        float 魔耗 = 试算(玩家,需求).魔耗;
        if (!资源管理器.尝试消耗(玩家,魔力值.ID,魔耗)) return false;
        到期 = 时刻 + 结算周期;
        预付 = new 预付额度(魔耗);
        return true;
    }

    public void 释放(ServerPlayer 玩家) {
        if (玩家.hasData(模组附件.出力分配表)) 出力管理器.分配(玩家).释放(来源);
    }
}
