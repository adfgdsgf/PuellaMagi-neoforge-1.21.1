package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.client.heartseed.放出流光;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.放出阵列;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.List;

/** 每位施法者一帧，所有分支共用包头。空帧同时结束蓄力和引导。 */
public record 放出流光包(int 来源,float 蓄力,float 单位半径,boolean 左手,boolean 随瞄,float 俯仰,float 偏航,List<光路> 光路组) implements CustomPacketPayload {
    /** 终点相对准星所在的视线坐标系传输，保留手部射线先撞到掩体时的横向偏移。 */
    public record 光路(float 横,float 纵,float 深,float 半径) {
        public static 光路 记录(Vec3 眼,放出阵列.朝向 视线,Vec3 末端,float 半径) {
            var 位移=末端.subtract(眼);
            return new 光路((float)位移.dot(视线.右()),(float)位移.dot(视线.上()),(float)位移.dot(视线.前()),半径);
        }
        public Vec3 末端(Vec3 眼,放出阵列.朝向 视线) {
            return 眼.add(视线.右().scale(横)).add(视线.上().scale(纵)).add(视线.前().scale(深));
        }
    }
    public static final Type<放出流光包> TYPE=new Type<>(资源工具.本mod("s2c/burst_flow"));
    @Override public Type<放出流光包> type() {return TYPE;}
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(来源);
        buf.writeFloat(蓄力);
        buf.writeFloat(单位半径);
        buf.writeBoolean(左手);
        buf.writeBoolean(随瞄);
        buf.writeFloat(俯仰);
        buf.writeFloat(偏航);
        buf.writeCollection(光路组,(b,路)->{
            b.writeFloat(路.横);
            b.writeFloat(路.纵);
            b.writeFloat(路.深);
            b.writeFloat(路.半径);
        });
    }
    public static 放出流光包 decode(FriendlyByteBuf buf) {
        return new 放出流光包(buf.readVarInt(),buf.readFloat(),buf.readFloat(),buf.readBoolean(),buf.readBoolean(),
                buf.readFloat(),buf.readFloat(),buf.readCollection(
                FriendlyByteBuf.limitValue(java.util.ArrayList::new,放出阵列.最大分支),
                b->new 光路(b.readFloat(),b.readFloat(),b.readFloat(),b.readFloat())));
    }
    public static void handle(放出流光包 包,IPayloadContext ctx) {放出流光.更新(包);}
}
