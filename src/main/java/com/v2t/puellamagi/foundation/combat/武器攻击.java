package com.v2t.puellamagi.foundation.combat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import java.util.function.Predicate;

/** 仅限服务端同步调用。为技能提供独立手持视图，不向客户端换手，不写回真实背包。 */
public final class 武器攻击 {
    private 武器攻击() {}
    private static final ThreadLocal<借用> 当前 = new ThreadLocal<>();

    static final class 借用 {
        private final ServerPlayer 玩家;
        private final 武器槽 槽;
        private final 手持属性 属性;
        private boolean 空手;
        private boolean 已蓄满;
        private ItemStack 临时主手 = ItemStack.EMPTY;
        private ItemStack 临时副手 = ItemStack.EMPTY;
        private double 空手攻击;

        private 借用(ServerPlayer 玩家, 武器槽 槽, 手持属性 属性) {
            this.玩家 = 玩家;
            this.槽 = 槽;
            this.属性 = 属性;
        }

        double 空手攻击() { return 空手攻击; }
        void 按完整攻击结算() { 已蓄满 = true; }

        void 归还() {
            // 退出手持视图后再处理第三方回调新放入的物品，避免对虚拟格子递归写入。
            if (!临时主手.isEmpty()) 玩家.getInventory().placeItemBackInInventory(临时主手);
            if (!临时副手.isEmpty()) 玩家.getInventory().placeItemBackInInventory(临时副手);
        }

        void 仅结算数值() {
            空手 = true;
            属性.卸下武器();
        }
    }

    static boolean 借用(ServerPlayer 玩家, 武器槽 槽, Predicate<借用> 回调) {
        if (!玩家.server.isSameThread()) throw new IllegalStateException("只能在服务端线程借用武器");
        if (当前.get() != null) return false;
        if (!槽.当前().isEmpty() && 玩家.getInventory().contains(栈 -> 栈 == 槽.当前())) return false;
        var 属性 = new 手持属性(玩家);
        var 视图 = new 借用(玩家, 槽, 属性);
        try (属性) {
            当前.set(视图);
            视图.空手攻击 = 属性.切换(槽.当前());
            return 回调.test(视图);
        } finally {
            当前.remove();
            视图.归还();
        }
    }

    public static boolean 在手中(ServerPlayer 玩家, 武器槽 槽, Runnable 回调) {
        return 借用(玩家, 槽, 视图 -> {
            回调.run();
            return true;
        });
    }

    private static 借用 查找(Object 主体) {
        var 借 = 当前.get();
        return 借 != null && (主体 == 借.玩家 || 主体 == 借.玩家.getInventory()) ? 借 : null;
    }

    public static boolean 正在借用(Object 主体) { return 查找(主体) != null; }

    /** 只读本次已经付清的攻击份额，真实左右键的冷却计数不变。 */
    public static boolean 完整效能(Object 主体) {
        var 借 = 查找(主体);
        return 借 != null && 借.已蓄满;
    }

    /** null 表示走原版读取，空栈表示当前没有手持物。 */
    public static ItemStack 读(Object 主体, EquipmentSlot 手) {
        var 借 = 查找(主体);
        if (借 == null || 手.getType() != EquipmentSlot.Type.HAND) return null;
        if (手 == EquipmentSlot.OFFHAND) return 借.临时副手;
        return 借.空手 ? 借.临时主手 : 借.槽.当前();
    }

    public static boolean 写(Object 主体, EquipmentSlot 手, ItemStack 栈) {
        var 借 = 查找(主体);
        if (借 == null || 手.getType() != EquipmentSlot.Type.HAND) return false;
        if (手 == EquipmentSlot.OFFHAND) 借.临时副手 = 栈;
        else if (借.空手) 借.临时主手 = 栈;
        else 借.槽.交换(栈);
        return true;
    }
}
