// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/net/世界预热包.java

package com.v2t.puellamagi.kekkai.net;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.kekkai.client.客户端世界池;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 世界预热包（S2C）—— 「请在本地建好这个维度的世界，我马上要往里面推区块」。
 *
 * <h2>为什么切换要分成"预热 / 推区块 / 切换"三个包</h2>
 * 合成一个包做不到无缝。建立 {@code ClientLevel} 与首次区块编译需要时间，
 * 推区块也需要时间；若这些都挤在"切换"那一刻做，玩家就会看到卡顿与空地形——
 * 也就是本系统要消灭的东西。
 *
 * <p>拆开之后，前两步藏在<b>展开阶段</b>（玩家还在外面看窥视窗口，几十 tick 的余量），
 * 第三步只是换几个指针，耗时可以忽略。三个包对应三个明确的时机，
 * 任何一步失败都能单独诊断。</p>
 *
 * <h2>为什么维度类型 ID 要随包传</h2>
 * 客户端建世界需要 {@code Holder<DimensionType>}。让客户端按维度键去猜类型
 * （例如"名字里带 kekkai 的就用 kekkai 类型"）会在将来有第二种结界维度时崩掉。
 * 服务端本来就知道答案，传过来即可，客户端不必有任何内置知识。
 */
public class 世界预热包 implements CustomPacketPayload {
    public static final Type<世界预热包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "kekkai/s2c/world_warmup"));

    @Override
    public Type<世界预热包> type() {
        return TYPE;
    }

    private final ResourceLocation 维度ID;
    private final ResourceLocation 维度类型ID;
    private final boolean 是平坦;
    private final long 生物群系种子;

    public 世界预热包(ResourceKey<Level> 维度, ResourceLocation 维度类型ID,
                      boolean 是平坦, long 生物群系种子) {
        this.维度ID = 维度.location();
        this.维度类型ID = 维度类型ID;
        this.是平坦 = 是平坦;
        this.生物群系种子 = 生物群系种子;
    }

    private 世界预热包(ResourceLocation 维度ID, ResourceLocation 维度类型ID,
                       boolean 是平坦, long 生物群系种子) {
        this.维度ID = 维度ID;
        this.维度类型ID = 维度类型ID;
        this.是平坦 = 是平坦;
        this.生物群系种子 = 生物群系种子;
    }

    public static void encode(世界预热包 packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.维度ID);
        buf.writeResourceLocation(packet.维度类型ID);
        buf.writeBoolean(packet.是平坦);
        buf.writeLong(packet.生物群系种子);
    }

    public static 世界预热包 decode(FriendlyByteBuf buf) {
        return new 世界预热包(
                buf.readResourceLocation(),
                buf.readResourceLocation(),
                buf.readBoolean(),
                buf.readLong());
    }

    /**
     * 建立（或确认已有）目标世界。
     *
     * <p>{@code FMLEnvironment.dist} 判断是必要的：本包的处理逻辑直接引用了
     * 客户端专有类，在专用服务器上若被执行会 {@code NoClassDefFoundError}。
     * 正常情况下 S2C 包不会在服务端被处理，但恶意客户端可以把包发回来。</p>
     */
    public static void handle(世界预热包 packet, IPayloadContext ctx) {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return;
        }
        客户端世界池.确保世界(
                ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, packet.维度ID),
                packet.维度类型ID,
                packet.是平坦,
                packet.生物群系种子);
    }
}
