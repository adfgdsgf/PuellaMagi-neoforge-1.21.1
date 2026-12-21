package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.world.受伤冷却;
import com.v2t.puellamagi.system.heartseed.cost.魔力观测;
import com.v2t.puellamagi.foundation.world.受击汇总;
import com.v2t.puellamagi.system.magic.魔力接触;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.IdentityHashMap;

/** 弹体消散和光束停止不应抹去已经送达的魔力。只在服务端当前世界的短暂受击窗口内存活。 */
@EventBusSubscriber(modid=常量.MOD_ID)
public final class 放出结算 {
    private 放出结算() {}
    private record 受击(ServerPlayer 主人,LivingEntity 目标,boolean 连续) {
        DamageSource 来源() {return 主人.damageSources().indirectMagic(主人,主人);}
        受击汇总.状态 状态(ServerLevel 世界) {
            if(主人.level()!=世界 || 目标.level()!=世界 || 主人.isRemoved() || !目标.isAlive()
                    || 目标.isRemoved() || !魔力接触.可作用(主人,目标)) return 受击汇总.状态.作废;
            return 受伤冷却.等待中(目标,来源())?受击汇总.状态.冷却:受击汇总.状态.可结算;
        }
        void 提交(double 威力) {
            if(目标.hurt(来源(),(float)威力)) 魔力观测.记录(主人,魔力观测.指标.魔力弹命中,1);
        }
    }
    private static final IdentityHashMap<ServerLevel,受击汇总<受击>> 各界=new IdentityHashMap<>();

    static void 送达(ServerPlayer 玩家,LivingEntity 目标,double 威力,boolean 连续,int 合并刻数) {
        var 世界=玩家.serverLevel();
        var 表=各界.computeIfAbsent(世界,k->new 受击汇总<>(受伤冷却.窗口));
        var 键=new 受击(玩家,目标,连续);
        if(连续) 表.持续(键,世界.getGameTime(),威力);
        else 表.单次(键,世界.getGameTime(),威力,合并刻数);
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void 刻末(ServerTickEvent.Post 事件) {
        // 玩家引导在连接更新时推进，晚于 LevelTickEvent.Post。整个服务刻结束后才能判断脱离。
        if(各界.isEmpty()) return;
        for(var 世界:事件.getServer().getAllLevels()) {
            var 表=各界.get(世界);
            if(表==null) continue;
            表.结算(世界.getGameTime(),键->键.状态(世界),受击::提交);
            if(表.为空()) 各界.remove(世界);
        }
    }
    @SubscribeEvent
    public static void 卸载(LevelEvent.Unload 事件) {
        if(事件.getLevel() instanceof ServerLevel 世界) 各界.remove(世界);
    }
}
