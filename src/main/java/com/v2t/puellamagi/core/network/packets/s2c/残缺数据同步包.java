// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/残缺数据同步包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.api.destruction.残缺数据;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 残缺数据同步包（S2C）——通用肢体破坏系统
 *
 * 服务端 → 客户端：推送某实体当前完整的 {@link 残缺数据}（唯一真相快照）。
 *
 * 使用时机：
 * - 破坏发生、数据变化时，由破坏服务推给所有跟踪该实体的客户端。
 * - 新玩家进入跟踪范围时补发（{@code 核心事件.开始跟踪实体}），保证后进入者也能正确渲染。
 * - 破坏恢复（数据清空）时同样推送，客户端据此清除缓存、还原模型。
 *
 * 客户端收到后整体覆盖本地缓存（服务端权威，客户端只读镜像）。
 */
public class 残缺数据同步包 implements CustomPacketPayload {
    public static final Type<残缺数据同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/dismemberment_data"));

    @Override
    public Type<残缺数据同步包> type() {
        return TYPE;
    }

    /** 目标实体的网络ID */
    private final int 实体ID;

    /** 该实体当前完整的残缺数据快照 */
    private final 残缺数据 数据;

    public 残缺数据同步包(int 实体ID, 残缺数据 数据) {
        this.实体ID = 实体ID;
        this.数据 = 数据;
    }

    public static void encode(残缺数据同步包 msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.实体ID);
        msg.数据.写入网络(buf);
    }

    public static 残缺数据同步包 decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        残缺数据 数据 = 残缺数据.读取网络(buf);
        return new 残缺数据同步包(id, 数据);
    }

    public static void handle(残缺数据同步包 msg, IPayloadContext ctx) {
        com.v2t.puellamagi.client.destruction.残缺客户端缓存.更新(msg.实体ID, msg.数据);
    }
}
