package com.v2t.puellamagi.system.restriction;

import com.v2t.puellamagi.api.destruction.身体机能;
import com.v2t.puellamagi.api.restriction.I限制来源;
import com.v2t.puellamagi.api.restriction.限制类型;
import com.v2t.puellamagi.常量;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.EnumSet;
import java.util.Set;

/** 只限制身体主动执行的动作，保留重力、击退和技能位移。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 身体限制来源 implements I限制来源 {
    private static final ResourceLocation 修正标识 = ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "body_function");

    public static boolean 生效(Player p) {
        return 行动限制管理器.应检查行动(p) && !p.isSpectator() && !p.isDeadOrDying();
    }

    @Override
    public String 获取来源名称() {
        return "身体机能";
    }

    @Override
    public Set<限制类型> 获取限制(Player p) {
        if (!生效(p)) return Set.of();
        var 状态 = 身体机能.读取(p);
        if (状态.完好()) return Set.of();

        var 限制 = EnumSet.noneOf(限制类型.class);
        // 现有“移动”限制会取消整段物理模拟。步行改由原版属性和输入控制。
        if (状态.下肢() <= 0) 限制.add(限制类型.跳跃);
        if (状态.手部(p.getMainArm()) <= 0) {
            限制.add(限制类型.攻击);
            限制.add(限制类型.破坏方块);
            if (状态.手部(p.getMainArm().getOpposite()) <= 0) {
                限制.add(限制类型.使用物品);
                限制.add(限制类型.交互方块);
                限制.add(限制类型.交互实体);
            }
        }
        return 限制;
    }

    private static boolean 缺手(Player p, InteractionHand hand) {
        if (!生效(p)) return false;
        var 主臂 = p.getMainArm();
        return 身体机能.读取(p).手部(hand == InteractionHand.MAIN_HAND ? 主臂 : 主臂.getOpposite()) <= 0;
    }

    // 这四类交互在双端均可取消。保留默认 PASS，让原版在主手缺失时继续尝试副手。
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 物品(PlayerInteractEvent.RightClickItem event) {
        if (缺手(event.getEntity(), event.getHand())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 方块(PlayerInteractEvent.RightClickBlock event) {
        if (缺手(event.getEntity(), event.getHand())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 实体(PlayerInteractEvent.EntityInteract event) {
        if (缺手(event.getEntity(), event.getHand())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 实体部位(PlayerInteractEvent.EntityInteractSpecific event) {
        if (缺手(event.getEntity(), event.getHand())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void 松手(LivingEntityUseItemEvent.Stop event) {
        if (event.getEntity() instanceof Player p && 缺手(p, event.getHand())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void 更新(PlayerTickEvent.Pre event) {
        var p = event.getEntity();
        if (p.isUsingItem() && 缺手(p, p.getUsedItemHand())) p.stopUsingItem();
        if (p.level().isClientSide) return;

        // 四项属性均由原版同步。只写自己的瞬时乘区，恢复或退出限制后撤销。
        double 下肢 = 1, 主手 = 1;
        if (生效(p)) {
            var 状态 = 身体机能.读取(p);
            下肢 = 状态.下肢();
            主手 = 状态.手部(p.getMainArm());
        }
        缩放(p, Attributes.MOVEMENT_SPEED, 下肢);
        缩放(p, Attributes.JUMP_STRENGTH, 下肢);
        缩放(p, Attributes.ATTACK_SPEED, 主手);
        缩放(p, Attributes.BLOCK_BREAK_SPEED, 主手);
    }

    private static void 缩放(Player p, Holder<Attribute> 属性, double 比例) {
        var 实例 = p.getAttribute(属性);
        if (实例 == null) return;
        var 原修正 = 实例.getModifier(修正标识);
        if (比例 >= 1) {
            if (原修正 != null) 实例.removeModifier(修正标识);
        } else if (原修正 == null || 原修正.amount() != 比例 - 1) {
            实例.addOrUpdateTransientModifier(new AttributeModifier(修正标识, 比例 - 1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }
}
