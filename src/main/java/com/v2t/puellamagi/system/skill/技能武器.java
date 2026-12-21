package com.v2t.puellamagi.system.skill;

import com.v2t.puellamagi.api.item.I绑定物品;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.combat.武器攻击;
import com.v2t.puellamagi.foundation.combat.武器命中;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import com.v2t.puellamagi.foundation.combat.武器槽;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** 能力只保存出手时的武器引用。物品的归属、转移和客户端显示由这里管理。 */
public final class 技能武器 {
    private 技能武器() {}
    public static final int 满格 = 1000;

    public static boolean 可放入(ItemStack 物品) {
        if (物品.isEmpty() || 物品.getCount() != 1 || 物品.getMaxStackSize() != 1
                || 物品.getItem() instanceof I绑定物品) return false;
        boolean[] 武器 = {false};
        物品.forEachModifier(EquipmentSlot.MAINHAND, (属性, 修饰) -> {
            if (属性.equals(Attributes.ATTACK_DAMAGE) || 属性.equals(Attributes.ATTACK_SPEED)) 武器[0] = true;
        });
        return 武器[0];
    }

    public static boolean 可交换(ItemStack 槽内, ItemStack 背包格) {
        return 背包格.isEmpty() ? !槽内.isEmpty() : 可放入(背包格);
    }

    public static 武器槽.引用 取用(ServerPlayer 玩家) {
        return 玩家 == null || !玩家.hasData(模组附件.技能武器) ? null : 玩家.getData(模组附件.技能武器).引用();
    }

    /** 共用一次武器结算。连击进度按需同步给本人，只有物品变化才重新发送物品栈。 */
    public static boolean 命中(ServerPlayer 玩家, LivingEntity 目标, DamageSource 来源, double 基础,
                              武器槽.引用 武器, double 等效秒数) {
        boolean 借用 = 武器 != null && 武器.有效();
        var 之前 = 借用 ? 武器.槽().当前().copy() : ItemStack.EMPTY;
        try {
            return 武器命中.结算(玩家, 目标, 来源, 基础, 武器, 等效秒数);
        } finally {
            if (借用) 同步(玩家, 武器, !ItemStack.matches(之前, 武器.槽().当前()));
        }
    }

    public static void 同步(ServerPlayer 玩家, 武器槽.引用 引用, boolean 物品变更) {
        if (物品变更) 玩家.syncData(模组附件.技能武器);
        int 值 = 引用 != null && 引用.有效() ? (int)Math.round(引用.效能().进度() * 满格) : 0;
        if (玩家.getData(模组附件.武器进度) != 值) 玩家.setData(模组附件.武器进度, 值);
    }

    /** 只允许背包与武器槽互换。客户端提交的选择必须仍与服务端物品和背包版本相符。 */
    public static boolean 交换(ServerPlayer 玩家, int 格, int 背包版本, Item 预期, Item 原武器) {
        if (!玩家.isAlive() || 玩家.isSpectator() || 玩家.isUsingItem() || 武器攻击.正在借用(玩家)
                || 玩家.containerMenu != 玩家.inventoryMenu || !玩家.containerMenu.getCarried().isEmpty()
                || 玩家.inventoryMenu.getStateId() != 背包版本) return false;
        var 背包 = 玩家.getInventory();
        var 槽 = 玩家.getData(模组附件.技能武器);
        if (槽.当前().getItem() != 原武器) return false;
        if (格 < 0 || 格 >= Inventory.INVENTORY_SIZE) return false;
        var 新件 = 背包.getItem(格);
        if (新件.getItem() != 预期 || !可交换(槽.当前(), 新件)) return false;
        背包.setItem(格, 槽.交换(新件));
        背包.setChanged();
        玩家.inventoryMenu.broadcastChanges();
        同步(玩家, 槽.引用(), true);
        return true;
    }

    /** 只跟随背包实际掉落的路径。保留物品栏时不会进入这里。 */
    public static void 随背包掉落(ServerPlayer 玩家) {
        if (!玩家.hasData(模组附件.技能武器)) return;
        var 槽 = 玩家.getData(模组附件.技能武器);
        if (槽.当前().isEmpty()) return;
        var 物品 = 槽.交换(ItemStack.EMPTY);
        if (!EnchantmentHelper.has(物品, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP))
            玩家.drop(物品, true, false);
        同步(玩家, null, true);
    }
}
