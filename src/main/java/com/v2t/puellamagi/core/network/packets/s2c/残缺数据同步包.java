package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.api.destruction.残缺数据;
import com.v2t.puellamagi.常量;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 新切面携带整套伤口，普通回血只同步本次补回的缺口比例。 */
public record 残缺数据同步包(int 实体ID,残缺数据 数据,int 新切面,float 修复量) implements CustomPacketPayload {
    public static final Type<残缺数据同步包> TYPE=new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID,"s2c/dismemberment_data"));

    @Override public Type<残缺数据同步包> type() { return TYPE; }

    /** Netty 可能稍后才编码，切换身体或继续治疗不能修改已经发出的快照。 */
    private static 残缺数据 快照(残缺数据 data) {
        var snapshot=new 残缺数据();
        snapshot.复制自(data);
        return snapshot;
    }

    public 残缺数据同步包(int id,残缺数据 data) { this(id,data,-1); }
    public 残缺数据同步包(int id,残缺数据 data,int cut) { this(id,快照(data),cut,0); }
    public static 残缺数据同步包 恢复(int id,float ratio) { return new 残缺数据同步包(id,null,-1,ratio); }

    public static void encode(残缺数据同步包 msg,FriendlyByteBuf buf) {
        buf.writeVarInt(msg.实体ID);
        buf.writeFloat(msg.修复量);
        if (msg.修复量>0) return;
        msg.数据.写入网络(buf);
        buf.writeVarInt(msg.新切面);
    }

    public static 残缺数据同步包 decode(FriendlyByteBuf buf) {
        int id=buf.readVarInt();
        float ratio=buf.readFloat();
        if (ratio>0) return 恢复(id,ratio);
        return new 残缺数据同步包(id,残缺数据.读取网络(buf),buf.readVarInt());
    }

    public static void handle(残缺数据同步包 msg,IPayloadContext ctx) {
        if (msg.修复量>0) com.v2t.puellamagi.client.destruction.伤口过渡.推进(msg.实体ID,msg.修复量);
        else com.v2t.puellamagi.client.destruction.残缺客户端缓存.更新(msg.实体ID,msg.数据,msg.新切面);
    }
}
