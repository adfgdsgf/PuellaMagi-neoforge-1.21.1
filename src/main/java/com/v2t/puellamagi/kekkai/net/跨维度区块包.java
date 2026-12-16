// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/net/跨维度区块包.java

package com.v2t.puellamagi.kekkai.net;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.kekkai.client.客户端世界池;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 跨维度区块包（S2C）—— 把<b>玩家当前不在的那个维度</b>的区块送到客户端。
 *
 * <h2>为什么不能直接发原版区块包</h2>
 * 原版 {@code ClientboundLevelChunkWithLightPacket} 里<b>没有维度字段</b>——
 * 它默认"区块当然属于玩家现在所在的世界"，因为原版从来不会同时持有两个世界。
 * 直接发的话，结界维度的区块会被塞进宿主世界的区块缓存里，
 * 表现为主世界某处的地形被结界地形覆盖。
 *
 * <p>故本包做的事就是<b>给原版包套一层维度标签</b>：内层字节完全是原版格式，
 * 外层多一个维度 ID。</p>
 *
 * <h2>为什么套壳而不是自己序列化区块</h2>
 * 区块的线格式（方块调色板、光照、方块实体 NBT）是 MC 内部细节，
 * 每个版本都在改。自己写一份序列化等于承诺跟着改，且一旦与原版有细微差异，
 * 症状是"某些方块显示错误"这种极难定位的问题。
 *
 * <p>套壳则借用原版的 {@code ClientboundLevelChunkWithLightPacket.STREAM_CODEC}，
 * 内层格式永远与原版一致。</p>
 *
 * <h2>为什么解码时不立刻应用</h2>
 * 见 {@link #handle}：应用需要把 {@code mc.level} 临时指向目标世界，
 * 这件事只能在主线程做。而解码在网络线程。故解码只把原版包造出来，
 * 应用由 NeoForge 在主线程调用 {@link #handle} 时完成。
 */
public class 跨维度区块包 implements CustomPacketPayload {
    public static final Type<跨维度区块包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "kekkai/s2c/cross_dimension_chunk"));

    @Override
    public Type<跨维度区块包> type() {
        return TYPE;
    }

    private final ResourceLocation 维度ID;

    /**
     * 内层原版包。
     *
     * <p>存已解析的对象而不是原始字节：字节数组要多留一份拷贝，
     * 而区块包是本系统里<b>最大</b>的包（一个区块可达数十 KB，
     * 预热半径 3 就是 49 个）。少一份拷贝在这里是实质的。</p>
     */
    private final ClientboundLevelChunkWithLightPacket 内层包;

    public 跨维度区块包(ResourceKey<Level> 维度, ClientboundLevelChunkWithLightPacket 内层包) {
        this.维度ID = 维度.location();
        this.内层包 = 内层包;
    }

    private 跨维度区块包(ResourceLocation 维度ID, ClientboundLevelChunkWithLightPacket 内层包) {
        this.维度ID = 维度ID;
        this.内层包 = 内层包;
    }

    public static void encode(跨维度区块包 packet, RegistryFriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.维度ID);
        // 直接借用原版写法，内层格式与原版完全一致
        ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buf, packet.内层包);
    }

    public static 跨维度区块包 decode(RegistryFriendlyByteBuf buf) {
        ResourceLocation 维度 = buf.readResourceLocation();
        return new 跨维度区块包(维度, ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(buf));
    }

    /**
     * 把区块应用到<b>目标维度</b>的世界里。
     *
     * <p>做法是借 {@link 客户端世界池#在维度上下文中执行} 临时把 {@code mc.level}
     * 指过去，然后调用原版的处理方法。这样区块反序列化、光照写入、方块实体创建
     * 三件事全部走原版逻辑，不存在平行实现分叉的可能
     * （详细理由见 {@code 在维度上下文中执行} 的注释）。</p>
     */
    public static void handle(跨维度区块包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(跨维度区块包 packet) {
            if (FMLEnvironment.dist != Dist.CLIENT) {
                return;
            }
            ClientPacketListener 连接 = Minecraft.getInstance().getConnection();
            if (连接 == null) {
                return;
            }
            ResourceKey<Level> 维度 = ResourceKey.create(Registries.DIMENSION, packet.维度ID);
            客户端世界池.在维度上下文中执行(维度,
                    () -> 连接.handleLevelChunkWithLight(packet.内层包));
        }
    }
}
