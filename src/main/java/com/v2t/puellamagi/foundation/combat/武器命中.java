package com.v2t.puellamagi.foundation.combat;

import net.minecraft.SharedConstants;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.EventHooks;

/** 保留技能本身的伤害来源和受击规则。复用攻击入口与物品命中回调，不再发动第二次近战。 */
public final class 武器命中 {
    private 武器命中() {}

    public static boolean 结算(ServerPlayer 玩家, LivingEntity 目标, DamageSource 来源, double 基础,
                              武器槽.引用 引用, double 等效秒数) {
        if (!(基础 > 0) || !Double.isFinite(基础)) return false;
        if (引用 == null || !引用.有效() || !(等效秒数 > 0) || !玩家.isAlive() || 玩家.isSpectator()) {
            return 目标.hurt(来源, (float)基础);
        }
        if (玩家 == 目标 || 玩家.level() != 目标.level() || !目标.isAttackable()
                || (目标 instanceof ServerPlayer 对方 && !玩家.canHarmPlayer(对方))) return false;

        return 武器攻击.借用(玩家, 引用.槽(), 视图 -> {
            var 物品 = 引用.槽().当前();
            var 武器来源 = 玩家.damageSources().playerAttack(玩家);
            float 攻击 = (float)玩家.getAttributeValue(Attributes.ATTACK_DAMAGE);
            float 附魔后 = EnchantmentHelper.modifyDamage(玩家.serverLevel(), 物品, 目标, 武器来源, 攻击);
            var 本次 = 引用.效能().试算(玩家.level().getGameTime(), 等效秒数,
                    玩家.getAttributeValue(Attributes.ATTACK_SPEED), 附魔后 - 视图.空手攻击(), SharedConstants.TICKS_PER_SECOND);
            if (本次.触发()) {
                视图.按完整攻击结算();
                if (!CommonHooks.onPlayerAttackTarget(玩家, 目标) || !目标.isAlive()) return false;
            } else {
                // 不足一次时，第三方受伤事件不能再从手里读到武器并额外触发。
                视图.仅结算数值();
            }
            float 伤害 = (float)(基础 + 本次.加成());
            if (!Float.isFinite(伤害) || !目标.hurt(来源, 伤害)) return false;
            引用.效能().提交(本次);
            if (本次.触发() && 引用.有效()) 命中后(玩家, 目标, 武器来源, 物品);
            return true;
        });
    }

    /** 保持原版顺序。物品可自行替换或消耗自身，不能用已损坏的旧栈覆盖替换品。 */
    private static void 命中后(ServerPlayer 玩家, LivingEntity 目标, DamageSource 来源, ItemStack 武器) {
        var 原件 = 武器.copy();
        boolean 生效 = 武器.hurtEnemy(目标, 玩家);
        EnchantmentHelper.doPostAttackEffectsWithItemSource(玩家.serverLevel(), 目标, 来源, 武器);
        if (!生效 || 武器.isEmpty()) return;
        武器.postHurtEnemy(目标, 玩家);
        if (武器.isEmpty()) {
            EventHooks.onPlayerDestroyItem(玩家, 原件, InteractionHand.MAIN_HAND);
            if (玩家.getMainHandItem() == 武器) 玩家.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
    }
}
