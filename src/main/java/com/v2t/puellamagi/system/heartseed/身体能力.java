package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.system.heartseed.enhance.强化方案;
import com.v2t.puellamagi.system.heartseed.enhance.强化状态;
import com.v2t.puellamagi.system.heartseed.enhance.强化效果;
import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForgeMod;

import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

final class 身体能力 {
    private 身体能力() {}

    static void 飞行(ServerPlayer p, boolean enable) {
        if (enable) p.setData(模组附件.飞行动力, 飞行供给.读取());
        else p.removeData(模组附件.飞行动力);
        修正(p, NeoForgeMod.CREATIVE_FLIGHT, 基础技能.飞行.获取ID(), enable ? 1 : 0, ADD_VALUE);
        if (enable || !p.mayFly()) p.getAbilities().flying = enable;
        p.fallDistance = 0;
        p.onUpdateAbilities();
    }

    static void 强化(ServerPlayer p, int level) {
        var 状态 = new 强化状态(强化方案.方案库.当前(p),level);
        var 效果 = 强化效果.计算(p, 状态);
        增幅(p, Attributes.MOVEMENT_SPEED, 效果.移速());
        增幅(p, Attributes.ATTACK_DAMAGE, 效果.攻击());
        if (level <= 0) p.removeData(模组附件.强化显现);
        else if (!状态.equals(p.getExistingData(模组附件.强化显现).orElse(null))) p.setData(模组附件.强化显现, 状态);
    }

    private static void 增幅(ServerPlayer p, Holder<Attribute> 属性, 强化效果.增益 增益) {
        var id = 基础技能.身体强化.获取ID();
        // 原版先加再乘。补偿自身倍率，换武器时由属性系统重新按实际攻击力计算。
        修正(p, 属性, id, 增益.固定() / (1 + 增益.比例()), ADD_VALUE);
        修正(p, 属性, id.withSuffix("/ratio"), 增益.比例(), ADD_MULTIPLIED_TOTAL);
    }

    static void 修正(LivingEntity p, Holder<Attribute> attribute, ResourceLocation id, double amount,
                   AttributeModifier.Operation operation) {
        var instance = p.getAttribute(attribute);
        if (instance == null) return;
        var old = instance.getModifier(id);
        if (old == null ? amount == 0 : old.amount() == amount && old.operation() == operation) return;
        instance.removeModifier(id);
        if (amount != 0) instance.addTransientModifier(new AttributeModifier(id, amount, operation));
    }
}
