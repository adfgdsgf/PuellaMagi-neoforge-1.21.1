package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.death.死亡抑制管理器;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * 死亡抑制状态同步包（S2C）
 *
 * <p>只携带<b>结论</b>（某玩家当前是否不该显示死亡），不携带成因。客户端表现层
 * （不倒地 / 不泛红）只需要这个布尔；把成因留在服务端，客户端就不必认识
 * 假死、预知阶段等任何业务概念。</p>
 *
 * <p>始终带 UUID，不像旧的假死包那样分"自己/别人"两种模式：目标是谁由字段说明，
 * 收发两端各自只有一条路径。</p>
 */
public class 死亡抑制同步包 implements CustomPacketPayload {
    public static final Type<死亡抑制同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/death_suppression"));

    @Override
    public Type<死亡抑制同步包> type() {
        return TYPE;
    }

    private final UUID 目标玩家UUID;
    private final boolean 抑制中;

    public 死亡抑制同步包(UUID 目标玩家UUID, boolean 抑制中) {
        this.目标玩家UUID = 目标玩家UUID;
        this.抑制中 = 抑制中;
    }

    public static void encode(死亡抑制同步包 msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.目标玩家UUID);
        buf.writeBoolean(msg.抑制中);
    }

    public static 死亡抑制同步包 decode(FriendlyByteBuf buf) {
        UUID 目标 = buf.readUUID();
        boolean 抑制 = buf.readBoolean();
        return new 死亡抑制同步包(目标, 抑制);
    }

    public static void handle(死亡抑制同步包 msg, IPayloadContext ctx) {
        死亡抑制管理器.设置客户端结论(msg.目标玩家UUID, msg.抑制中);
    }
}
