// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/灾厄标记同步包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.客户端灾厄标记缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 灾厄标记同步包（S2C）
 *
 * <h2>用途</h2>
 * 服务端把"<b>本玩家</b>当前标记的所有目标"下发给该玩家客户端，供灾厄标记 HUD 在目标头顶显示。
 * 标记是<b>使用者私人视角</b>（只有打标记者看得到自己标记了谁），故只发给来源使用者本人。
 *
 * <h2>为何带位置</h2>
 * 被标记目标可能远在渲染范围外（灾厄是远程压迫），客户端不一定有其实体，故服务端直接带上
 * 世界坐标+维度，HUD 据此投影到屏幕（与队友头像 HUD 同理）。
 *
 * <h2>强度/易损为何服务端算好直接发</h2>
 * 二者全由服务端权威计算（强度走距离曲线、易损是服务端累积值），客户端<b>不复刻任何公式</b>，
 * 纯显示收到的数值——符合"逻辑单一来源"。HUD 用环形进度表强度、×N.N 数字表易损。
 *
 * <p>全量替换语义：每次下发即客户端当前完整标记列表，包里没有的目标视为已取消标记。</p>
 */
public class 灾厄标记同步包 implements CustomPacketPayload {
    public static final Type<灾厄标记同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/calamity_mark"));

    @Override
    public Type<灾厄标记同步包> type() {
        return TYPE;
    }

    /**
     * 单条被标记目标
     *
     * @param 目标UUID 被标记实体UUID
     * @param x        目标世界坐标X
     * @param y        目标世界坐标Y（用于HUD投影，取略高于头顶处由HUD再加偏移）
     * @param z        目标世界坐标Z
     * @param 维度      目标所在维度（跨维度则HUD不显示）
     * @param 强度      0~1，HUD环形进度
     * @param 易损      ≥1.0 倍率，HUD ×N.N 数字
     */
    public record 条目(UUID 目标UUID, double x, double y, double z,
                       ResourceLocation 维度, float 强度, float 易损) {}

    private final List<条目> 标记列表;

    public 灾厄标记同步包(List<条目> 标记列表) {
        this.标记列表 = 标记列表;
    }

    // ==================== 编解码 ====================

    public static void encode(灾厄标记同步包 packet, FriendlyByteBuf buf) {
        buf.writeInt(packet.标记列表.size());
        for (条目 e : packet.标记列表) {
            buf.writeUUID(e.目标UUID);
            buf.writeDouble(e.x);
            buf.writeDouble(e.y);
            buf.writeDouble(e.z);
            buf.writeResourceLocation(e.维度);
            buf.writeFloat(e.强度);
            buf.writeFloat(e.易损);
        }
    }

    public static 灾厄标记同步包 decode(FriendlyByteBuf buf) {
        int size = buf.readInt();
        List<条目> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(new 条目(
                    buf.readUUID(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readResourceLocation(),
                    buf.readFloat(),
                    buf.readFloat()
            ));
        }
        return new 灾厄标记同步包(list);
    }

    // ==================== 处理 ====================

    public static void handle(灾厄标记同步包 packet, IPayloadContext ctx) {
        客户端灾厄标记缓存.更新标记(packet.标记列表);
    }
}
