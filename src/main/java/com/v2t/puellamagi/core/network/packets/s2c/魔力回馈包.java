package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.client.heartseed.感应微光;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.magic.波动采样.感应;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.ArrayList;
import java.util.List;

/** 只向感受者发送来向、强弱和局部色相，不传坐标、实体编号或所有者。 */
public record 魔力回馈包(boolean 接触, List<感应> 波纹) implements CustomPacketPayload {
    public static final int 感知间隔 = 4;
    public static final int 显示上限 = 24;
    public static final Type<魔力回馈包> TYPE = new Type<>(资源工具.本mod("s2c/mana_feedback"));
    @Override public Type<魔力回馈包> type() { return TYPE; }

    public static void 触感(ServerPlayer 玩家, Vec3 来向) {
        网络工具.发送给玩家(玩家, new 魔力回馈包(true, List.of(new 感应(0, 来向))));
    }

    public void encode(FriendlyByteBuf 包) {
        包.writeBoolean(接触);
        包.writeCollection(波纹, (b, 感) -> {
            b.writeByte(感.波纹());
            var v = 感.来向();
            b.writeFloat((float)v.x).writeFloat((float)v.y).writeFloat((float)v.z);
        });
    }

    public static 魔力回馈包 decode(FriendlyByteBuf 包) {
        boolean 接触 = 包.readBoolean();
        var 点 = 包.readCollection(FriendlyByteBuf.limitValue(ArrayList::new, 显示上限),
                b -> new 感应(b.readUnsignedByte(), new Vec3(b.readFloat(), b.readFloat(), b.readFloat())));
        return new 魔力回馈包(接触, 点);
    }

    public static void handle(魔力回馈包 包, IPayloadContext 上下文) {
        感应微光.接收(包);
    }
}
