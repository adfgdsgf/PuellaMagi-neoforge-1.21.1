// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/net/结界同步包.java

package com.v2t.puellamagi.kekkai.net;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.kekkai.api.I结界;
import com.v2t.puellamagi.kekkai.api.结界快照;
import com.v2t.puellamagi.kekkai.api.结界阶段;
import com.v2t.puellamagi.kekkai.client.客户端结界缓存;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * 结界同步包（S2C）—— 告知客户端「哪里有一组传送面，它们现在处于什么状态」。
 *
 * <h2>同步的是「造面的材料」，不是「面本身」</h2>
 * 六张窗口面 + 最多六张循环面，逐面下发要写十二组原点与两条轴向量，
 * 而这些量全部由 {@code (宿主中心, 结界中心, 半边长, 竖直循环)} 唯一确定，
 * 且服务端与客户端用的是<b>同一个</b> {@code 面组装器}。
 *
 * <p>下发材料让"服务端的面"与"客户端的面"在构造上就不可能分叉；
 * 逐面下发则会引入一类极难查的 bug：某一面的轴向写反，于是那一面的法向朝里，
 * 表现为"从某个方向靠近结界会被吸进去"，而其余五面正常。</p>
 *
 * <h2>为什么是全量而不是增量</h2>
 * 一个结界的全部可视信息只有十来个标量，全量包不过几十字节，而结界的
 * 状态变化次数在整个生命周期里是<b>个位数</b>（展开→消散→闭合→收束）。
 * 增量同步在这种规模下唯一的作用是引入"客户端漏了一条增量，之后全错"。
 *
 * <p>故每次状态变化就整包重发，客户端整条替换快照（{@code 结界快照} 是 record，
 * 替换是原子的）。这也让"中途进入视野的玩家"只需收一个包就完全同步。</p>
 *
 * <h2>为什么下发「结界中心」而不是「格号」</h2>
 * 格号 → 坐标的换算依赖 {@code 结界配置} 的格间距与每行格数，而那是 {@code COMMON}
 * 类型配置——联机时客户端那份<b>可能与服务端不同</b>。若下发格号让客户端自己算，
 * 两边配置一旦不一致，客户端组出的面会指向另一片空间，透视里出现别人的结界内容，
 * 而实际穿越（服务端判定）却把人送到正确的地方——观感与判定分裂。
 *
 * <p>坐标是服务端算好的<b>事实</b>，下发事实而不是下发"算事实的材料"。
 * 半边长同理：它在服务端已被 {@code 夹紧半边长} 处理过，下发夹紧后的结果。</p>
 *
 * <h2>为什么下发阶段时长，却不下发阶段起始时刻</h2>
 * 时长同上，是本次展开的事实（且同样受 COMMON 配置分歧影响）。
 *
 * <p>起始时刻则相反：<b>绝不下发</b>。服务端 gameTime 与客户端 gameTime 是两个
 * 各自推进的时钟，用服务端时刻去减客户端时钟可能得负值，于是整段动画被判成
 * "还没开始"而一帧不画。客户端在收包这一刻用自己的 gameTime 打戳
 * （见 {@link #handle}）。本项目已在护盾受击上踩过这个坑。</p>
 */
public class 结界同步包 implements CustomPacketPayload {
    public static final Type<结界同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "kekkai/s2c/barrier_sync"));

    @Override
    public Type<结界同步包> type() {
        return TYPE;
    }

    private final UUID id;

    /** 拥有者；可为 null（命令生成的无主结界）。 */
    private final UUID 拥有者;

    private final ResourceKey<Level> 宿主维度;

    /**
     * 这个结界的空间<b>开在哪个维度</b>里。
     *
     * <p><b>必须下发</b>，且理由与 {@link #入口形态ID} 完全同类：客户端要拿它
     * 去世界池里取那个 {@code ClientLevel} 来做离屏取景（见 {@code 传送面渲染器}），
     * 还要在穿越时切到它去（见 {@code 客户端穿越管理器}）。</p>
     *
     * <p>不让客户端"按模板查"：模板可能来自只装在服务端的附属模组，那时客户端
     * 会回落到默认模板，于是它取景的维度与服务端判定的维度不是同一个——
     * 症状是"窗口里显示的是别的结界的内容，而走进去到了正确的地方"。
     * 结界住在哪是<b>这一次展开的事实</b>，与坐标同属包内容
     * （见类注释「下发事实而不是算事实的材料」）。</p>
     */
    private final ResourceKey<Level> 结界维度;

    private final double 宿主X;
    private final double 宿主Y;
    private final double 宿主Z;

    /** 该结界在结界维度里占据的 cell 中心——窗口面映射的落点、循环面的中心。 */
    private final double 结界X;
    private final double 结界Y;
    private final double 结界Z;

    /** 半边长（中心到面的距离），<b>不是</b>全边长。 */
    private final double 半边长;

    /** 上下两张面是否也参与循环。影响客户端要不要画顶底两扇窗。 */
    private final boolean 竖直循环;

    /**
     * 用哪种入口形态摆面。
     *
     * <p><b>必须下发</b>：形态决定法向朝内还是朝外，而法向同时决定
     * 「从哪一侧穿得过去」与「站在哪一侧看得见」。若让客户端自己按模板查，
     * 就要求客户端也持有模板表——而模板可能来自只装在服务端的附属模组，
     * 那时客户端会回落到默认形态，于是画出来的面与服务端判定的面朝向相反：
     * 看得见却穿不过去，或反之。形态是「这一次展开用的是哪种」这个事实，
     * 与坐标同属包内容（见类注释「下发事实而不是算事实的材料」）。</p>
     */
    private final ResourceLocation 入口形态ID;

    /**
     * 展开时施法者的水平朝向。
     *
     * <p>有正面的形态（门）用它定位。不下发的话客户端只能猜，
     * 而猜错的表现是「门画在东边、实际能走进去的门在北边」。</p>
     */
    private final Direction 朝向;

    private final String 阶段名;
    private final int 阶段时长;

    public 结界同步包(UUID id, UUID 拥有者, ResourceKey<Level> 宿主维度,
                      double 宿主X, double 宿主Y, double 宿主Z,
                      ResourceKey<Level> 结界维度,
                      double 结界X, double 结界Y, double 结界Z,
                      double 半边长, boolean 竖直循环,
                      ResourceLocation 入口形态ID, Direction 朝向,
                      String 阶段名, int 阶段时长) {
        this.id = id;
        this.拥有者 = 拥有者;
        this.宿主维度 = 宿主维度;
        this.结界维度 = 结界维度;
        this.宿主X = 宿主X;
        this.宿主Y = 宿主Y;
        this.宿主Z = 宿主Z;
        this.结界X = 结界X;
        this.结界Y = 结界Y;
        this.结界Z = 结界Z;
        this.半边长 = 半边长;
        this.竖直循环 = 竖直循环;
        this.入口形态ID = 入口形态ID;
        this.朝向 = 朝向;
        this.阶段名 = 阶段名;
        this.阶段时长 = 阶段时长;
    }

    /**
     * 从服务端结界构造同步包。
     *
     * <p>提供这个工厂而不是让发包处逐个取字段，是为了让"哪些字段要同步"
     * 只有一处定义。新增可视字段时若忘了在这里加，编译期就能被构造器参数数量抓到；
     * 而散落在各发包点的话只会静默漏同步。</p>
     */
    public static 结界同步包 由结界(I结界 结界) {
        Vec3 宿主 = 结界.获取宿主中心();
        Vec3 内部 = 结界.获取结界中心();
        return new 结界同步包(
                结界.获取ID(),
                结界.获取拥有者(),
                结界.获取宿主维度(),
                宿主.x, 宿主.y, 宿主.z,
                结界.获取结界维度(),
                内部.x, 内部.y, 内部.z,
                结界.获取半边长(),
                结界.是否竖直循环(),
                结界.获取入口形态ID(),
                结界.获取朝向(),
                结界.获取阶段().获取序列化名(),
                结界.获取阶段时长());
    }

    // ==================== 编解码 ====================

    public static void encode(结界同步包 packet, FriendlyByteBuf buf) {
        buf.writeUUID(packet.id);
        // 可空 UUID：先写存在标志。不用"全零 UUID 当哨兵"是因为那要求全零永不是合法玩家ID，
        // 属于隐式假设；一个 boolean 换来的是显式且不可能出错。
        buf.writeBoolean(packet.拥有者 != null);
        if (packet.拥有者 != null) {
            buf.writeUUID(packet.拥有者);
        }
        buf.writeResourceLocation(packet.宿主维度.location());
        buf.writeDouble(packet.宿主X);
        buf.writeDouble(packet.宿主Y);
        buf.writeDouble(packet.宿主Z);
        buf.writeResourceLocation(packet.结界维度.location());
        buf.writeDouble(packet.结界X);
        buf.writeDouble(packet.结界Y);
        buf.writeDouble(packet.结界Z);
        buf.writeDouble(packet.半边长);
        buf.writeBoolean(packet.竖直循环);
        buf.writeResourceLocation(packet.入口形态ID);
        // 朝向用 3D 数据序号（Direction 的稳定序号），不用 name()：
        // 前者是原版为网络传输提供的紧凑编码，后者是字符串且大小写敏感。
        buf.writeVarInt(packet.朝向.get3DDataValue());
        buf.writeUtf(packet.阶段名);
        buf.writeVarInt(packet.阶段时长);
    }

    public static 结界同步包 decode(FriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        UUID 拥有者 = buf.readBoolean() ? buf.readUUID() : null;
        // 两个维度分开读，且顺序与 encode 严格对应。
        // 不复用同一个局部变量：宿主与结界维度<b>可以相同</b>（同维度结界），
        // 若这里图省事只读一个，那种情形下反而看不出错，等到出现真正跨维度的
        // 结界时才炸——而那时症状是"窗口取景取到了自己"，极难归因。
        ResourceKey<Level> 宿主维度 =
                ResourceKey.create(Registries.DIMENSION, buf.readResourceLocation());
        double 宿主X = buf.readDouble();
        double 宿主Y = buf.readDouble();
        double 宿主Z = buf.readDouble();
        ResourceKey<Level> 结界维度 =
                ResourceKey.create(Registries.DIMENSION, buf.readResourceLocation());
        return new 结界同步包(id, 拥有者, 宿主维度,
                宿主X, 宿主Y, 宿主Z,
                结界维度,
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readBoolean(),
                buf.readResourceLocation(),
                Direction.from3DDataValue(buf.readVarInt()),
                buf.readUtf(), buf.readVarInt());
    }

    // ==================== 处理 ====================

    /**
     * 在客户端建立/替换快照，起始时刻用<b>本地</b> gameTime 打戳（理由见类注释）。
     *
     * <p>取 {@code Minecraft#level} 仅仅是为了拿一个客户端时钟；此处不要求
     * 玩家当前就在宿主维度——结界快照对<b>两侧</b>都有用（外侧画窗、内侧画循环面），
     * 故不能因为"当前维度不是宿主维度"就丢弃。</p>
     */
    public static void handle(结界同步包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(结界同步包 packet) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
            结界快照 快照 = new 结界快照(
                    packet.id,
                    packet.拥有者,
                    packet.宿主维度,
                    new Vec3(packet.宿主X, packet.宿主Y, packet.宿主Z),
                    packet.结界维度,
                    new Vec3(packet.结界X, packet.结界Y, packet.结界Z),
                    packet.半边长,
                    packet.竖直循环,
                    packet.入口形态ID,
                    packet.朝向,
                    结界阶段.由序列化名(packet.阶段名),
                    level.getGameTime(),
                    packet.阶段时长);
            客户端结界缓存.更新(快照);
        }
    }
}
