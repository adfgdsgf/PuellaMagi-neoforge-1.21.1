package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.foundation.physics.弹性碰撞;
import com.v2t.puellamagi.foundation.rope.绳材;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** 还原凝成时的物性。已经并入截面的股数不能再按编辑参数叠加一遍。 */
final class 线材存档 {
    private 线材存档() {}
    private static final StreamCodec<io.netty.buffer.ByteBuf,丝线参数> 参数 = ByteBufCodecs.fromCodec(丝线参数.CODEC);
    static void 写入(FriendlyByteBuf b, 线材 线) {
        var 绳 = 线.物性();
        b.writeVarInt(线.股数());
        b.writeVarInt(线.魔力().投入());
        参数.encode(b,线.参数());
        写物性(b,绳);
    }

    static void 写物性(FriendlyByteBuf b,绳材 绳) {
        var 材质 = 绳.截面().材料();
        b.writeDouble(材质.单位强度()).writeDouble(材质.屈服比()).writeDouble(材质.延展率());
        b.writeDouble(绳.单位半径()).writeDouble(绳.弹性模量()).writeDouble(绳.单位线密度());
        b.writeDouble(绳.绕线摩擦()).writeDouble(绳.碰撞().轻载恢复系数());
    }

    static 线材 读取(FriendlyByteBuf b) {
        var 注入 = new 线材.注入(b.readVarInt(),b.readVarInt());
        var 方案 = 参数.decode(b);
        return new 线材(注入,读物性(b,注入.股数()),方案);
    }

    static 绳材 读物性(FriendlyByteBuf b,double area) {
        var 材质 = new 受拉材料(b.readDouble(),b.readDouble(),b.readDouble());
        return new 绳材(new 受拉材料.截面(材质,area), b.readDouble(),b.readDouble(),
                b.readDouble(),b.readDouble(),new 弹性碰撞(b.readDouble()));
    }
}
