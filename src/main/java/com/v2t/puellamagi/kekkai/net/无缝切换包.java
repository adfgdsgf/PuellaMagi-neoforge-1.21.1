// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/net/无缝切换包.java

package com.v2t.puellamagi.kekkai.net;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.kekkai.client.客户端世界池;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

/**
 * 无缝切换包（S2C）—— 三步握手的<b>最后一步</b>：换指针。
 *
 * <h2>本包是整个系统的关键替代品</h2>
 * 它顶替的是原版 {@code ClientboundRespawnPacket}。那个包会重建
 * {@code ClientLevel} 并弹出"正在加载地形"，而这里只是把已经建好、
 * 已经填好区块的世界换上来。用户要的"看不到加载新地形"就落在这一个包上。
 *
 * <h2>为什么带位置，且必须在切换后设置</h2>
 * 切换维度必然伴随坐标跳变（宿主坐标 → 结界 cell 坐标）。若先设位置再换世界，
 * 那一帧玩家会用<b>新坐标</b>在<b>旧世界</b>里做碰撞——旧世界那个坐标处
 * 可能是实心岩石，于是被挤出去或卡住。故顺序固定为：换世界 → 设位置。
 *
 * <h2>为什么要抑制这一帧的插值</h2>
 * 客户端对玩家位置做插值以平滑网络抖动。切换时坐标是<b>真的</b>跳了几千格，
 * 插值会把这个跳变演绎成一次高速飞行（视觉上是"被拽过去"）。
 * 故切换后要把上一帧位置也设成新位置，让插值差为零。
 * 鬼打墙的折返同样吃这个亏，处理方式相同。
 */
public class 无缝切换包 implements CustomPacketPayload {
    public static final Type<无缝切换包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "kekkai/s2c/seamless_transition"));

    @Override
    public Type<无缝切换包> type() {
        return TYPE;
    }

    private final ResourceLocation 维度ID;
    private final double x;
    private final double y;
    private final double z;

    /**
     * 落地后要不要把视角摆成某个 yaw。{@code null} = 保持原朝向。
     *
     * <h3>为什么是可空的，而不是"总是带一个 yaw"</h3>
     * 两条路径对视角的要求<b>相反</b>：
     * <ul>
     *   <li><b>进入结界</b>：内容作者规定了"进来之后面朝哪"（见 {@code I结界内容#求入场朝向}），
     *       这样"标志性建筑在背后十格"才可能与进入前的朝向无关。故必须摆正。</li>
     *   <li><b>鬼打墙折返</b>：玩家自己不知道发生了穿越，动一下视角就是纯粹的失控。
     *       故绝不能碰。</li>
     * </ul>
     * 若做成"总是带 yaw"，折返路径就得传"当前 yaw"——那是一次无意义的往返，
     * 且客户端拿到的值比本地实际视角旧半个 RTT，表现为鼠标被轻微拽回去。
     * 可空则让"不要动"成为一个明确的、零成本的表达。
     */
    @Nullable
    private final Float 落地朝向;

    /**
     * 是否清掉玩家的速度。
     *
     * <p>被"卷入"结界时应当清零（那是一次强制搬运，保留速度会让人一进去就往前冲），
     * 而鬼打墙折返时<b>绝不能清</b>——折返的全部要点就是"你还在往前走"。
     * 同一个包服务两种场景，故做成参数而不是写死。</p>
     */
    private final boolean 清除速度;

    public 无缝切换包(ResourceKey<Level> 维度, double x, double y, double z,
                      boolean 清除速度, @Nullable Float 落地朝向) {
        this.维度ID = 维度.location();
        this.x = x;
        this.y = y;
        this.z = z;
        this.清除速度 = 清除速度;
        this.落地朝向 = 落地朝向;
    }

    private 无缝切换包(ResourceLocation 维度ID, double x, double y, double z,
                       boolean 清除速度, @Nullable Float 落地朝向) {
        this.维度ID = 维度ID;
        this.x = x;
        this.y = y;
        this.z = z;
        this.清除速度 = 清除速度;
        this.落地朝向 = 落地朝向;
    }

    public static void encode(无缝切换包 packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.维度ID);
        buf.writeDouble(packet.x);
        buf.writeDouble(packet.y);
        buf.writeDouble(packet.z);
        buf.writeBoolean(packet.清除速度);
        // 可空字段用"存在标志 + 值"编码。不能用哨兵值（如 Float.NaN 或 999）：
        // yaw 的合法范围是全体实数（原版不做归一化，可以是 720），
        // 任何哨兵都可能与真实值撞上。
        buf.writeBoolean(packet.落地朝向 != null);
        if (packet.落地朝向 != null) {
            buf.writeFloat(packet.落地朝向);
        }
    }

    public static 无缝切换包 decode(FriendlyByteBuf buf) {
        ResourceLocation 维度ID = buf.readResourceLocation();
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        boolean 清除速度 = buf.readBoolean();
        Float 落地朝向 = buf.readBoolean() ? buf.readFloat() : null;
        return new 无缝切换包(维度ID, x, y, z, 清除速度, 落地朝向);
    }

    public static void handle(无缝切换包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(无缝切换包 packet) {
            if (FMLEnvironment.dist != Dist.CLIENT) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer 玩家 = mc.player;
            if (玩家 == null) {
                return;
            }

            ResourceKey<Level> 维度 = ResourceKey.create(Registries.DIMENSION, packet.维度ID);

            // 目标世界必须已经预热过。没有就说明预热包丢了或时序反了——
            // 此时宁可什么都不做（玩家留在原地），也不要现场建世界：
            // 现建等于把"建世界 + 首次区块编译"塞进这一帧，那就是卡顿 + 空地形，
            // 恰好是本系统要消灭的现象。服务端的握手超时逻辑会兜住这种情况。
            if (!客户端世界池.含有(维度)) {
                PuellaMagi.LOGGER.warn("[结界] 收到切换包但世界 {} 未预热，已放弃切换",
                        packet.维度ID);
                return;
            }

            // ---- 第一步：换世界 ----
            if (!客户端世界池.切换到(维度)) {
                return;
            }

            // ---- 第二步：设位置 ----
            玩家.setPos(packet.x, packet.y, packet.z);

            // ---- 第二步半：摆正视角（仅进入结界时）----
            //
            // 必须在这里做，而不是让服务端 teleportTo 带过去：服务端设的 yaw
            // 会被客户端的下一个移动包<b>覆盖</b>（客户端认为自己才是视角的权威），
            // 于是摆正在几十毫秒后被撤销。写在客户端这一侧才是终局。
            //
            // xRot（俯仰）刻意不动：内容作者关心的是"面朝哪一边"，
            // 而强行把俯仰归零会在玩家正抬头时把镜头猛地压平。
            if (packet.落地朝向 != null) {
                玩家.setYRot(packet.落地朝向);
                // yRotO 是上一帧的 yaw，插值用它与当前值求中间角。
                // 不同步的话这次转向会被画成一次快速甩头。
                玩家.yRotO = packet.落地朝向;
                // 身体与头部朝向也要跟上，否则第三人称/别人看到的模型
                // 会朝着旧方向，且要花十几 tick 才慢慢转过来。
                玩家.setYHeadRot(packet.落地朝向);
                玩家.yHeadRotO = packet.落地朝向;
                玩家.setYBodyRot(packet.落地朝向);
                玩家.yBodyRotO = packet.落地朝向;
            }

            // ---- 第三步：抹掉插值 ----
            // xo/yo/zo 是"上一帧位置"，插值用它与当前位置求中间值。
            // 不抹的话，这次几千格的跳变会被画成一次高速飞行。
            玩家.xo = packet.x;
            玩家.yo = packet.y;
            玩家.zo = packet.z;
            玩家.xOld = packet.x;
            玩家.yOld = packet.y;
            玩家.zOld = packet.z;

            if (packet.清除速度) {
                玩家.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            }
        }
    }
}
