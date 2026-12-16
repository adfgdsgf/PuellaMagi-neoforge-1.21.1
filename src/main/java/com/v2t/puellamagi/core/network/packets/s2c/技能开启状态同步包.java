// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/技能开启状态同步包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.客户端技能开启缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 服务端 → 客户端：同步"当前处于开启状态的技能集合"
 *
 * <p><b>为什么需要这个包</b>：{@code I技能.是否开启()} 的各实现查的都是<b>服务端权威状态</b>
 * （时停管理器 / 预知状态管理 / 技能自有静态表）。客户端那份副本恒为空，
 * 于是客机上"技能是否开启"恒为 false → 技能栏金色边框永不亮、已开启的切换类技能还会误显示蓄力条。
 * 主机看着正常纯属巧合：主机的客户端与服务端同处一个 JVM，客户端代码直接读到了服务端静态表。</p>
 *
 * <p><b>通用通道，非逐技能特判</b>：服务端只按 {@code 支持开关状态()} 这一行为特征收集，
 * 不认识任何具体技能。任何技能（含日后新增）只要声明支持开关状态，自动进入本通道，无需改动此处。</p>
 *
 * <p><b>脏检查后才发</b>：集合与上次相同则不发包（见 技能管理器.同步开启状态），
 * 故这是"状态变化事件"而非每 tick 轮询流量。</p>
 */
public class 技能开启状态同步包 implements CustomPacketPayload {
    public static final Type<技能开启状态同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/skill_enabled_state"));

    @Override
    public Type<技能开启状态同步包> type() {
        return TYPE;
    }

    private final UUID 玩家UUID;
    private final Set<ResourceLocation> 开启技能集合;

    public 技能开启状态同步包(UUID 玩家UUID, Set<ResourceLocation> 开启技能集合) {
        this.玩家UUID = 玩家UUID;
        this.开启技能集合 = 开启技能集合;
    }

    public static void encode(技能开启状态同步包 packet, FriendlyByteBuf buf) {
        buf.writeUUID(packet.玩家UUID);
        buf.writeVarInt(packet.开启技能集合.size());
        for (ResourceLocation 技能ID : packet.开启技能集合) {
            buf.writeResourceLocation(技能ID);
        }
    }

    public static 技能开启状态同步包 decode(FriendlyByteBuf buf) {
        UUID uuid = buf.readUUID();
        int 数量 = buf.readVarInt();
        Set<ResourceLocation> 集合 = new HashSet<>();
        for (int i = 0; i < 数量; i++) {
            集合.add(buf.readResourceLocation());
        }
        return new 技能开启状态同步包(uuid, 集合);
    }

    public static void handle(技能开启状态同步包 packet, IPayloadContext ctx) {
        客户端技能开启缓存.更新(packet.玩家UUID, packet.开启技能集合);
    }
}
