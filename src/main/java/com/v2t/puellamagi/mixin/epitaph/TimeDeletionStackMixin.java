package com.v2t.puellamagi.mixin.epitaph;

import com.v2t.puellamagi.system.ability.time.epitaph.影响标记表;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 物品堆叠兼容Mixin
 *
 * 问题：时间删除的NBT隐藏tag影响物品堆叠
 * 同类物品一个有tag一个没有→ MC认为不同 → 不堆叠
 *
 * 修复：堆叠判断时临时忽略我们的tag
 * 只影响堆叠判断 → 不影响其他逻辑
 */
@Mixin(ItemStack.class)
public class TimeDeletionStackMixin {

    @Inject(method = "isSameItemSameComponents", at = @At("HEAD"), cancellable = true)
    private static void compareWithoutMarker(ItemStack stack, ItemStack other, CallbackInfoReturnable<Boolean> cir) {
        if (!影响标记表.物品有标记(stack) && !影响标记表.物品有标记(other)) return;
        ItemStack left = stack.copy();
        ItemStack right = other.copy();
        影响标记表.移除物品标记(left);
        影响标记表.移除物品标记(right);
        cir.setReturnValue(ItemStack.isSameItemSameComponents(left, right));
    }
}
