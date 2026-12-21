package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.physics.直线行程;
import com.v2t.puellamagi.client.heartseed.魔力弹特效;
import com.v2t.puellamagi.system.heartseed.魔力弹道;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

/** 初始事件提供行程，后续只在截面变化或终止时发送。份量是绝对值，重复更新不会二次扣减。 */
public record 魔力弹事件包(int id, int 来源, 事件 类别, @Nullable 魔力弹道 弹道, double 份量, double 距离,魔力底色 底色,float 扩散半径)
        implements CustomPacketPayload {
    public enum 事件 { 起始, 衰减, 命中, 转向 }

    public static final Type<魔力弹事件包> TYPE = new Type<>(资源工具.本mod("s2c/mana_bolt"));
    @Override public Type<魔力弹事件包> type() { return TYPE; }

    public static 魔力弹事件包 起始(int id, 魔力弹道 路径) {return 起始(id,路径,魔力底色.默认);}
    public static 魔力弹事件包 起始(int id, 魔力弹道 路径,魔力底色 色) {
        return 起始(id,路径,色,-1);
    }
    public static 魔力弹事件包 起始(int id,魔力弹道 路径,魔力底色 色,int 来源) {
        return new 魔力弹事件包(id, 来源, 事件.起始, 路径, 路径.初始().份量(), 0,色,0);
    }

    public static 魔力弹事件包 转向(int id, 魔力弹道 路径) {
        return new 魔力弹事件包(id, -1, 事件.转向, 路径, 路径.初始().份量(), 0,魔力底色.默认,0);
    }

    public static 魔力弹事件包 衰减(int id, double 份量) {
        return new 魔力弹事件包(id, -1, 事件.衰减, null, 份量, 0,魔力底色.默认,0);
    }

    public static 魔力弹事件包 命中(int id, double 距离, double 份量) {
        return 命中(id,距离,份量,0);
    }
    public static 魔力弹事件包 命中(int id,double 距离,double 份量,float 半径) {
        return new 魔力弹事件包(id,-1,事件.命中,null,份量,距离,魔力底色.默认,半径);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(id);
        buf.writeEnum(类别);
        buf.writeDouble(份量);
        if (类别 == 事件.命中) buf.writeDouble(距离).writeFloat(扩散半径);
        if (弹道 == null) return;
        var 行程 = 弹道.行程();
        buf.writeVec3(行程.起点());
        buf.writeVec3(行程.方向());
        buf.writeDouble(行程.全长());
        buf.writeDouble(行程.速度());
        buf.writeDouble(弹道.初始().单位半径());
        buf.writeBoolean(弹道.左手());
        if(类别==事件.起始) {buf.writeInt(底色.值());buf.writeVarInt(来源);}
    }

    public static 魔力弹事件包 decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        var 类别 = buf.readEnum(事件.class);
        double 份量 = buf.readDouble();
        return switch (类别) {
            case 起始, 转向 -> {
                var 行程 = new 直线行程(buf.readVec3(), buf.readVec3(), buf.readDouble(), buf.readDouble());
                var 路径 = new 魔力弹道(行程, new 能量截面(份量, buf.readDouble()), buf.readBoolean());
                yield 类别 == 事件.起始 ? 起始(id, 路径,new 魔力底色(buf.readInt()),buf.readVarInt()) : 转向(id, 路径);
            }
            case 衰减 -> 衰减(id, 份量);
            case 命中 -> 命中(id, buf.readDouble(), 份量,buf.readFloat());
        };
    }

    public static void handle(魔力弹事件包 包, IPayloadContext ctx) {
        switch (包.类别) {
            case 起始 -> 魔力弹特效.生成(包.id, 包.弹道,包.底色,包.来源);
            case 转向 -> 魔力弹特效.转向(包.id, 包.弹道);
            case 衰减 -> 魔力弹特效.衰减(包.id, 包.份量);
            case 命中 -> 魔力弹特效.命中(包.id, 包.距离, 包.份量,包.扩散半径);
        }
    }
}
