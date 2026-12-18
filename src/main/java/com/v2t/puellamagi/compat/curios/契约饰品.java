package com.v2t.puellamagi.compat.curios;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.Optional;
import java.util.function.Predicate;

/** 只查询启用中的功能槽。保留 Curios 的槽标识，由调用者判断物品归属及有效性。 */
public final class 契约饰品 {
    private 契约饰品() {}

    public record 佩戴(String 槽, ItemStack 物品) {
        /** 槽位只提供空间语义。未声明解剖位置的饰品沿用对应系列的默认基点。 */
        public Vec3 位置(Player player, Vec3 fallback) {
            double height=player.getBbHeight(), eye=player.getEyeHeight();
            var center=player.getBoundingBox().getCenter();
            return switch (槽) {
                case "head" -> player.getEyePosition();
                case "necklace" -> player.position().add(0,2*eye-height,0);
                case "body","back" -> center.lerp(player.getEyePosition(),.5);
                case "belt" -> center;
                case "hands","bracelet","ring" -> {
                    double side=player.getMainArm()==HumanoidArm.RIGHT ? -1 : 1;
                    yield center.add(new Vec3(side*player.getBbWidth()/2,0,0).yRot((float)Math.toRadians(-player.yBodyRot)));
                }
                default -> fallback;
            };
        }
    }

    public static Optional<佩戴> 查找(Player p, Predicate<ItemStack> test) {
        return CuriosApi.getCuriosInventory(p)
                .flatMap(inventory -> inventory.findFirstCurio(test))
                .map(found -> new 佩戴(found.slotContext().identifier(), found.stack()));
    }
}
