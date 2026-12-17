// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/资源同步包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * 资源同步包（S2C）
 *
 * <h2>只发给本人</h2>
 * 资源余额是<b>私人信息</b>（别人不需要知道你还剩多少魔力），故只发给玩家自己，
 * 与"护盾状态发给所有追踪者"形成对比——判据是"这信息是否影响他人的决策与观感"。
 * 若将来要做队友资源条，那是另一条<b>刻意</b>的队伍同步链路，而非把本包广播出去。
 *
 * <h2>为什么三个量都要传</h2>
 * HUD 必须能表达"上限被出力预留冻结了一块"这件事：
 * <ul>
 *     <li><b>当前值</b> → 条的填充长度</li>
 *     <li><b>有效上限</b> → 条的可用长度（分母）</li>
 *     <li><b>基础上限</b> → 条的全长，被冻结的那段以灰色/斜纹显示</li>
 * </ul>
 * 只传"当前值 + 有效上限"的话，玩家看到的是"条整体变短"，无法分辨
 * "我的上限被自己的出力档位占用了"还是"我被削弱了"——而这是他主动选择的结果，必须看得见。
 *
 * <h2>全量替换语义</h2>
 * 每次下发即客户端当前完整资源列表，包里没有的资源视为该玩家不再拥有（条目被移除）。
 * 资源种类数量极少（个位数），全量传输的成本远低于维护增量一致性的复杂度。
 */
public class 资源同步包 implements CustomPacketPayload {
    public static final Type<资源同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/resources"));

    @Override
    public Type<资源同步包> type() {
        return TYPE;
    }

    /**
     * 单条资源状态。
     *
     * @param 资源ID   资源类型ID
     * @param 当前值   当前可用量
     * @param 基础上限 未扣除预留的上限（HUD 画全长）
     * @param 有效上限 基础上限 − 预留额度（HUD 画可用长度）
     */
    public record 条目(ResourceLocation 资源ID, float 当前值,
                       float 基础上限, float 有效上限) {}

    private final List<条目> 资源列表;

    public 资源同步包(List<条目> 资源列表) {
        this.资源列表 = (资源列表 != null) ? 资源列表 : new ArrayList<>();
    }

    public List<条目> 获取资源列表() {
        return 资源列表;
    }

    // ==================== 编解码 ====================

    public static void encode(资源同步包 packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.资源列表.size());
        for (条目 e : packet.资源列表) {
            buf.writeResourceLocation(e.资源ID());
            buf.writeFloat(e.当前值());
            buf.writeFloat(e.基础上限());
            buf.writeFloat(e.有效上限());
        }
    }

    public static 资源同步包 decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        List<条目> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(new 条目(
                    buf.readResourceLocation(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat()
            ));
        }
        return new 资源同步包(list);
    }

    // ==================== 处理 ====================

    /**
     * 写入客户端玩家<b>自己的资源池 Capability</b>，而非另建一份客户端缓存。
     *
     * <h3>为什么不用独立的客户端缓存</h3>
     * 资源池是挂在 Player 上的 Capability，客户端玩家实体<b>同样持有</b>它。
     * 若再建一个 {@code 客户端资源缓存}，同一份数据在客户端就有两个存放处，
     * 于是"读哪一个"成了每个调用点各自的选择——服务端逻辑读 Capability、
     * HUD 读缓存，两者只要有一处漏写就会出现"HUD 恒为 0 而判定却正常"这类
     * 极难定位的分裂（本次整合中就实际发生过）。
     *
     * <p>直接写 Capability 的收益：{@code 污浊度资源.当前百分比} 之类的读取方法
     * <b>双端通用</b>，HUD 与服务端逻辑走同一条路径，不可能读到不同的值。</p>
     */
    public static void handle(资源同步包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(资源同步包 packet) {
            var player = Minecraft.getInstance().player;
            if (player == null) {
                return;
            }
            玩家能力.获取资源池(player).ifPresent(池 -> {
                java.util.Set<ResourceLocation> 收到的 = new java.util.HashSet<>();
                for (条目 e : packet.获取资源列表()) {
                    池.应用同步(e.资源ID(), e.当前值(), e.基础上限(), e.有效上限());
                    收到的.add(e.资源ID());
                }
                // 全量替换语义：包里没有的资源表示玩家已不再拥有，必须移除而非保留
                池.保留仅(收到的);
            });
        }
    }
}
