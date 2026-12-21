package com.v2t.puellamagi.foundation.combat;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** 玩家独立持有的一件武器。换装令旧弹体的引用失效，物品耐久变化不影响引用。 */
public final class 武器槽 {
    public static final Codec<武器槽> 编码 = ItemStack.OPTIONAL_CODEC.xmap(武器槽::读取, 武器槽::当前);
    public static final StreamCodec<RegistryFriendlyByteBuf, 武器槽> 同步 =
            ItemStack.OPTIONAL_STREAM_CODEC.map(武器槽::读取, 武器槽::当前);

    private static 武器槽 读取(ItemStack 物品) {
        var 槽 = new 武器槽();
        槽.交换(物品);
        return 槽;
    }

    private ItemStack 武器 = ItemStack.EMPTY;
    private 攻击效能 效能 = new 攻击效能();

    public ItemStack 当前() { return 武器; }

    public ItemStack 交换(ItemStack 放入) {
        if (放入.getCount() > 1) throw new IllegalArgumentException("武器槽只容纳一件物品");
        var 原件 = 武器;
        if (放入 != 原件) {
            武器 = 放入;
            效能 = new 攻击效能();
        }
        return 原件;
    }

    public record 引用(武器槽 槽, 攻击效能 效能) {
        public boolean 有效() { return 槽.效能 == 效能 && !槽.当前().isEmpty(); }
    }

    public 引用 引用() { return 武器.isEmpty() ? null : new 引用(this, 效能); }
}
