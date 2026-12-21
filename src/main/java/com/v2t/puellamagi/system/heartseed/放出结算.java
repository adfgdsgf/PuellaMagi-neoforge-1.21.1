package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.combat.武器槽;
import com.v2t.puellamagi.system.skill.技能武器;
import com.v2t.puellamagi.foundation.world.受伤冷却;
import com.v2t.puellamagi.foundation.world.持续伤害;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.core.config.心之种配置;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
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
    static final int 光束间隔=SharedConstants.TICKS_PER_SECOND/10;
    private static final ResourceLocation 迟缓=资源工具.本mod("beam_slowdown");
    private static final IdentityHashMap<ServerLevel,放出结算> 各界=new IdentityHashMap<>();

    private final 受击汇总<受击> 待结算=new 受击汇总<>(光束间隔,受伤冷却.窗口);
    private final IdentityHashMap<LivingEntity,Long> 减速到期=new IdentityHashMap<>();
    private 放出结算() {}

    /** 先合并送达的份量，再统一计算技能伤害和武器贡献。换装后的新攻击不能混入旧批次。 */
    record 来源(ServerPlayer 主人, double 单位威力, 武器槽.引用 武器) {
        double 基础伤害(double 份量) { return 单位威力 * 份量; }
    }

    private record 受击(来源 放出,LivingEntity 目标,boolean 连续) {
        ServerPlayer 主人() { return 放出.主人(); }
        DamageSource 来源() {
            var 魔法=主人().damageSources().indirectMagic(主人(),主人());
            return 连续?new 持续伤害(魔法):魔法;
        }
        受击汇总.状态 状态(ServerLevel 世界) {
            if(主人().level()!=世界 || 目标.level()!=世界 || 主人().isRemoved() || !目标.isAlive()
                    || 目标.isRemoved() || !魔力接触.可作用(主人(),目标)) return 受击汇总.状态.作废;
            return 受伤冷却.等待中(目标,来源())?受击汇总.状态.冷却:受击汇总.状态.可结算;
        }
    }

    private static void 调速(LivingEntity 目标,double 减速) {
        身体能力.修正(目标,Attributes.MOVEMENT_SPEED,迟缓,-减速,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    private void 提交(受击 键,double 份量) {
        var 目标=键.目标();
        if (!技能武器.命中(键.主人(), 目标, 键.来源(), 键.放出().基础伤害(份量),
                键.放出().武器(), 份量 * 心之种配置.每份武器秒数.get())) return;
        魔力观测.记录(键.主人(),魔力观测.指标.魔力弹命中,1);
        if(键.连续() && 目标.isAlive()) {
            // 只有实际受击才刷新同一个临时修饰符，不随光束数量或入射方向叠加。
            调速(目标,心之种配置.光束减速比例.get());
            减速到期.put(目标,目标.level().getGameTime()+光束间隔);
        }
    }

    private void 推进(ServerLevel 世界) {
        long 现在=世界.getGameTime();
        待结算.结算(现在,键->键.状态(世界),this::提交);
        减速到期.entrySet().removeIf(项->{
            var 目标=项.getKey();
            if(目标.level()==世界 && 目标.isAlive() && 现在<项.getValue()) return false;
            调速(目标,0);
            return true;
        });
    }

    static void 送达(来源 放出,LivingEntity 目标,double 份量,boolean 连续,int 合并刻数) {
        var 世界=放出.主人().serverLevel();
        var 表=各界.computeIfAbsent(世界,k->new 放出结算()).待结算;
        var 键=new 受击(放出,目标,连续);
        if(连续) 表.持续(键,世界.getGameTime(),份量);
        else 表.单次(键,世界.getGameTime(),份量,合并刻数);
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void 刻末(ServerTickEvent.Post 事件) {
        // 玩家引导在连接更新时推进，晚于 LevelTickEvent.Post。整个服务刻结束后才能判断脱离。
        if(各界.isEmpty()) return;
        for(var 世界:事件.getServer().getAllLevels()) {
            var 表=各界.get(世界);
            if(表==null) continue;
            表.推进(世界);
            if(表.待结算.为空() && 表.减速到期.isEmpty()) 各界.remove(世界);
        }
    }
    @SubscribeEvent
    public static void 卸载(LevelEvent.Unload 事件) {
        if(!(事件.getLevel() instanceof ServerLevel 世界)) return;
        var 表=各界.remove(世界);
        if(表!=null) 表.减速到期.keySet().forEach(目标->调速(目标,0));
    }
}
