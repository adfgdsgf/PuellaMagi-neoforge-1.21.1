package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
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
        var id = 基础技能.身体强化.获取ID();
        修正(p, Attributes.MOVEMENT_SPEED, id, level * 心之种配置.速度.get(), ADD_MULTIPLIED_BASE);
        修正(p, Attributes.JUMP_STRENGTH, id, level * 心之种配置.跳跃.get(), ADD_MULTIPLIED_BASE);
        修正(p, Attributes.ATTACK_DAMAGE, id, level * 心之种配置.攻击.get(), ADD_VALUE);
        修正(p, Attributes.ARMOR, id, level * 心之种配置.护甲.get(), ADD_VALUE);
        if (level > 0) p.setData(模组附件.强化显现, level);
        else p.removeData(模组附件.强化显现);
    }

    static void 修正(ServerPlayer p, Holder<Attribute> attribute, ResourceLocation id, double amount,
                   AttributeModifier.Operation operation) {
        var instance = p.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        if (amount != 0) instance.addTransientModifier(new AttributeModifier(id, amount, operation));
    }
}
