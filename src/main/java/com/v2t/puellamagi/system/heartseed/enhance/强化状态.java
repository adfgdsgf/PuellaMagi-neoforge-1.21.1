package com.v2t.puellamagi.system.heartseed.enhance;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** 属性和显影读取同一次分配，观察者无需接收别人的方案集。 */
public record 强化状态(强化分配 分配,int 投入) {
    public static final 强化状态 关闭=new 强化状态(强化分配.全身,0);
    public static final StreamCodec<FriendlyByteBuf,强化状态> 编码=StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(强化分配::new,强化分配::掩码),强化状态::分配,
            ByteBufCodecs.VAR_INT,强化状态::投入,强化状态::new);
    public float 跨步高度(float 原高度) {
        return 投入 > 0 && 分配.包含(强化分配.部位.双腿) ? Math.max(原高度, 1f) : 原高度;
    }

    public double 强度(强化分配.部位 区域) { return 分配.强度(区域,投入); }
}
