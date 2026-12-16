package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.phantom.客户端命运虚影缓存;
import com.v2t.puellamagi.client.phantom.命运身驱动器;
import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 命运虚影同步包（S2C）—— 只发给<b>真实线观察者</b>（时删者）
 *
 * <h3>装什么</h3>
 * <p>时删后"已作废但仍应呈现"的命运态，两类：</p>
 * <ul>
 *   <li><b>命运身帧</b>：各时删者在命运里该处的位置/朝向/动作 → 客户端拿它驱动半透明假玩家。</li>
 *   <li><b>虚影方块</b>：时删者在命运里改过、真实线并未发生的方块 → 客户端渲染阶段画半透明。</li>
 * </ul>
 *
 * <h3>为什么独立成包，不塞进 复刻帧同步包</h3>
 * <p>客户端判"本体是否被帧驱动"看的就是"帧表里有没有我的UUID"。命运身帧若混进那张帧表，
 * 时删者本体会立刻被命运帧拖回命运位置——正是此前修好的"时删者位置被拉回"同一病根。
 * 故走独立包、落独立缓存表，与既有帧通道<b>物理隔离</b>，那条已验证正常的链路一行不碰。</p>
 *
 * <h3>空包语义</h3>
 * <p>两张表皆空 = "虚影结束"，客户端据此清缓存并回收全部命运身载体。
 * 时删/回放结束时由服务端发一次，无需另设结束通知包。</p>
 */
public class 命运虚影同步包 implements CustomPacketPayload {
    public static final Type<命运虚影同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/fate_phantom"));

    @Override
    public Type<命运虚影同步包> type() {
        return TYPE;
    }

    private final Map<UUID, 实体帧数据> 命运身当前帧;
    private final Map<UUID, 实体帧数据> 命运身上一帧;
    private final Map<BlockPos, BlockState> 虚影方块;

    public 命运虚影同步包(Map<UUID, 实体帧数据> 命运身当前帧,
                          Map<UUID, 实体帧数据> 命运身上一帧,
                          Map<BlockPos, BlockState> 虚影方块) {
        this.命运身当前帧 = 命运身当前帧;
        this.命运身上一帧 = 命运身上一帧;
        this.虚影方块 = 虚影方块;
    }

    /**
     * 构建"虚影结束"空包
     */
    public static 命运虚影同步包 结束() {
        return new 命运虚影同步包(new HashMap<>(), new HashMap<>(), new HashMap<>());
    }

    // ==================== 编解码 ====================

    public static void encode(命运虚影同步包 packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.命运身当前帧.size());
        for (Map.Entry<UUID, 实体帧数据> entry : packet.命运身当前帧.entrySet()) {
            buf.writeUUID(entry.getKey());
            entry.getValue().encode(buf);
        }

        buf.writeVarInt(packet.命运身上一帧.size());
        for (Map.Entry<UUID, 实体帧数据> entry : packet.命运身上一帧.entrySet()) {
            buf.writeUUID(entry.getKey());
            entry.getValue().encode(buf);
        }

        buf.writeVarInt(packet.虚影方块.size());
        for (Map.Entry<BlockPos, BlockState> entry : packet.虚影方块.entrySet()) {
            buf.writeBlockPos(entry.getKey());
            // 与 方块批量更新包 同一编码手法：方块状态ID（含 mod 方块，注册表统一分配）
            buf.writeVarInt(Block.getId(entry.getValue()));
        }
    }

    public static 命运虚影同步包 decode(FriendlyByteBuf buf) {
        int 当前数 = buf.readVarInt();
        Map<UUID, 实体帧数据> 当前帧 = new HashMap<>(当前数);
        for (int i = 0; i < 当前数; i++) {
            UUID uuid = buf.readUUID();
            当前帧.put(uuid, 实体帧数据.decode(buf));
        }

        int 上一数 = buf.readVarInt();
        Map<UUID, 实体帧数据> 上一帧 = new HashMap<>(上一数);
        for (int i = 0; i < 上一数; i++) {
            UUID uuid = buf.readUUID();
            上一帧.put(uuid, 实体帧数据.decode(buf));
        }

        int 方块数 = buf.readVarInt();
        Map<BlockPos, BlockState> 方块表 = new HashMap<>(方块数);
        for (int i = 0; i < 方块数; i++) {
            BlockPos pos = buf.readBlockPos();
            方块表.put(pos, Block.stateById(buf.readVarInt()));
        }

        return new 命运虚影同步包(当前帧, 上一帧, 方块表);
    }

    // ==================== 客户端处理 ====================

    public static void handle(命运虚影同步包 packet, IPayloadContext ctx) {
        boolean 结束 = packet.命运身当前帧.isEmpty() && packet.虚影方块.isEmpty();

        if (结束) {
            客户端命运虚影缓存.清除全部();
            命运身驱动器.清除全部();
            return;
        }

        客户端命运虚影缓存.更新(packet.命运身当前帧, packet.命运身上一帧, packet.虚影方块);
        // 立刻按新集合增删载体：与缓存同一 tick 生效，避免"帧到了但没有载体"的空窗
        命运身驱动器.同步命运身集合();
    }
}
