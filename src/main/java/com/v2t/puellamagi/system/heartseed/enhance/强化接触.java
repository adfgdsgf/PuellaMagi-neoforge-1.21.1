package com.v2t.puellamagi.system.heartseed.enhance;

import com.v2t.puellamagi.core.event.护甲结算前事件;
import com.v2t.puellamagi.core.event.本次防护;
import com.v2t.puellamagi.system.destruction.命中定位;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.bus.api.EventPriority;
import com.v2t.puellamagi.core.network.packets.s2c.受力显现包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.heartseed.enhance.强化分配.部位;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** 伤害已结算才反馈。投射物不把远处的命中计为手部施力。 */
@EventBusSubscriber(modid=常量.MOD_ID)
public final class 强化接触 {
    private 强化接触() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void 防护(护甲结算前事件 事件) {
        if (!(事件.getEntity() instanceof ServerPlayer p) || !p.hasData(模组附件.强化显现) || 事件.getAmount() <= 0) return;
        var 源 = 事件.getSource();
        if (源.is(DamageTypeTags.BYPASSES_ARMOR) || 源.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        var 状态 = p.getData(模组附件.强化显现);
        var 接触 = 命中定位.查询(p, 源);
        var 命中 = 接触.map(命中定位.接触::区域);
        double 覆盖 = 状态.分配().受击覆盖(命中);
        if (覆盖 == 0) return;
        var 效果 = 强化效果.计算(p, 状态);
        var 偏移 = 接触.map(命中定位.接触::相对位置).orElse(Vec3.ZERO);
        事件.防护(new 本次防护(
                值 -> 效果.护甲().增量(值) * 覆盖, 值 -> 效果.韧性().增量(值) * 覆盖,
                效果.抵御() * 覆盖, () -> {
                    double 份额 = 命中.map(强化分配::对应).map(状态.分配()::份额).orElse(覆盖);
                    基础技能.记录强化负荷(p, 状态, 份额);
                    网络工具.发送给追踪者和自己(p, new 受力显现包(p.getId(), false, 事件.getAmount(), 偏移));
                }));
    }

    @SubscribeEvent public static void 接触(LivingDamageEvent.Post 事件) {
        float 量=事件.getNewDamage();
        if(!(量>0)) return;
        var 源=事件.getSource();
        var 受方=事件.getEntity();
        if(源.getDirectEntity() instanceof ServerPlayer p && p!=受方 && p.hasData(模组附件.强化显现)) {
            基础技能.记录发力(p,部位.双臂);
            网络工具.发送给追踪者和自己(p,new 受力显现包(p.getId(),true,量,Vec3.ZERO));
        }
    }
}
