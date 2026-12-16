package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.replay.recording.录制管理器;
import com.v2t.puellamagi.system.replay.input.玩家输入帧;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * 录制输入上报包（C2S）
 *
 * 录制期间客户端每tick发送给服务端
 * 包含：移动输入 + 视角 + 键盘事件 + 鼠标事件 + 光标位置 + 射线结果
 */
public class 录制输入上报包 implements CustomPacketPayload {
    public static final Type<录制输入上报包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/recording_input"));

    @Override
    public Type<录制输入上报包> type() {
        return TYPE;
    }

    private final float 前后输入;
    private final float 左右输入;
    private final boolean 跳跃;
    private final boolean 潜行;
    private final boolean 冲刺;
    private final float yRot;
    private final float xRot;
    private final int 选中槽位;
    private final List<玩家输入帧.键盘事件> 键盘事件列表;
    private final List<玩家输入帧.鼠标事件> 鼠标事件列表;
    private final double cursorX;
    private final double cursorY;

    private final int hitType;
    private final BlockPos hitBlockPos;
    private final Direction hitDirection;
    private final double hitX, hitY, hitZ;
    private final boolean hitInside;
    private final int hitEntityId;
    /** 本 tick 内所有渲染帧的视角样本（高密度朝向采样）：每个 float[]={yaw角度增量, pitch角度增量} */
    private final List<float[]> 视角样本;

    public 录制输入上报包(float forward, float left, boolean jumping,boolean sneaking, boolean sprinting,
                          float yRot, float xRot, int selectedSlot,
                          List<玩家输入帧.键盘事件> keyboardEvents,
                          List<玩家输入帧.鼠标事件> mouseEvents,
                          double cursorX, double cursorY,
                          int hitType,
                          BlockPos hitBlockPos, Direction hitDirection,
                          double hitX, double hitY, double hitZ,
                          boolean hitInside, int hitEntityId,
                          List<float[]> 视角样本) {
        this.前后输入 = forward;
        this.左右输入 = left;
        this.跳跃 = jumping;
        this.潜行 = sneaking;
        this.冲刺 = sprinting;
        this.yRot = yRot;
        this.xRot = xRot;
        this.选中槽位 = selectedSlot;
        this.键盘事件列表 = keyboardEvents != null ? keyboardEvents : new ArrayList<>();
        this.鼠标事件列表 = mouseEvents != null ? mouseEvents : new ArrayList<>();
        this.cursorX = cursorX;
        this.cursorY = cursorY;
        this.hitType = hitType;
        this.hitBlockPos = hitBlockPos;
        this.hitDirection = hitDirection;
        this.hitX = hitX;
        this.hitY = hitY;
        this.hitZ = hitZ;
        this.hitInside = hitInside;
        this.hitEntityId = hitEntityId;
        this.视角样本 = 视角样本 != null ? 视角样本 : new ArrayList<>();
    }

    // ==================== 编解码 ====================

    public static void encode(录制输入上报包 packet, FriendlyByteBuf buf) {
        buf.writeFloat(packet.前后输入);
        buf.writeFloat(packet.左右输入);
        buf.writeBoolean(packet.跳跃);
        buf.writeBoolean(packet.潜行);
        buf.writeBoolean(packet.冲刺);
        buf.writeFloat(packet.yRot);
        buf.writeFloat(packet.xRot);
        buf.writeVarInt(packet.选中槽位);

        buf.writeVarInt(packet.键盘事件列表.size());
        for (玩家输入帧.键盘事件 event : packet.键盘事件列表) {
            event.encode(buf);
        }

        buf.writeVarInt(packet.鼠标事件列表.size());
        for (玩家输入帧.鼠标事件 event : packet.鼠标事件列表) {
            event.encode(buf);
        }

        buf.writeDouble(packet.cursorX);
        buf.writeDouble(packet.cursorY);

        buf.writeByte(packet.hitType);
        if (packet.hitType == 1) {
            buf.writeBlockPos(packet.hitBlockPos);
            buf.writeEnum(packet.hitDirection);
            buf.writeDouble(packet.hitX);
            buf.writeDouble(packet.hitY);
            buf.writeDouble(packet.hitZ);
            buf.writeBoolean(packet.hitInside);
        } else if (packet.hitType == 2) {
            buf.writeVarInt(packet.hitEntityId);
            buf.writeDouble(packet.hitX);
            buf.writeDouble(packet.hitY);
            buf.writeDouble(packet.hitZ);
        }

        // 视角样本（高密度朝向采样）：本 tick 渲染帧样本组
        buf.writeVarInt(packet.视角样本.size());
        for (float[] sample : packet.视角样本) {
            buf.writeFloat(sample[0]);
            buf.writeFloat(sample[1]);
        }
    }

    public static 录制输入上报包 decode(FriendlyByteBuf buf) {
        float forward = buf.readFloat();
        float left = buf.readFloat();
        boolean jumping = buf.readBoolean();
        boolean sneaking = buf.readBoolean();
        boolean sprinting = buf.readBoolean();
        float yRot = buf.readFloat();
        float xRot = buf.readFloat();
        int selectedSlot = buf.readVarInt();

        int keyCount = buf.readVarInt();
        List<玩家输入帧.键盘事件> keys = new ArrayList<>(keyCount);
        for (int i = 0; i < keyCount; i++) {
            keys.add(玩家输入帧.键盘事件.decode(buf));
        }

        int mouseCount = buf.readVarInt();
        List<玩家输入帧.鼠标事件> mouseEvents = new ArrayList<>(mouseCount);
        for (int i = 0; i < mouseCount; i++) {
            mouseEvents.add(玩家输入帧.鼠标事件.decode(buf));
        }

        double cursorX = buf.readDouble();
        double cursorY = buf.readDouble();

        int hitType = buf.readByte();
        BlockPos hitBlockPos = null;
        Direction hitDirection = null;
        double hitX = 0, hitY = 0, hitZ = 0;
        boolean hitInside = false;
        int hitEntityId = -1;

        if (hitType == 1) {
            hitBlockPos = buf.readBlockPos();
            hitDirection = buf.readEnum(Direction.class);
            hitX = buf.readDouble();
            hitY = buf.readDouble();
            hitZ = buf.readDouble();
            hitInside = buf.readBoolean();
        } else if (hitType == 2) {
            hitEntityId = buf.readVarInt();
            hitX = buf.readDouble();
            hitY = buf.readDouble();
            hitZ = buf.readDouble();
        }

        // 视角样本（高密度朝向采样）
        int sampleCount = buf.readVarInt();
        List<float[]> 视角样本 = new ArrayList<>(sampleCount);
        for (int i = 0; i < sampleCount; i++) {
            视角样本.add(new float[]{buf.readFloat(), buf.readFloat()});
        }

        return new 录制输入上报包(forward, left, jumping, sneaking, sprinting,
                yRot, xRot, selectedSlot, keys, mouseEvents,
                cursorX, cursorY,
                hitType, hitBlockPos, hitDirection, hitX, hitY, hitZ, hitInside, hitEntityId,
                视角样本);
    }

    // ==================== 处理 ====================

    public static void handle(录制输入上报包 packet, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;

        玩家输入帧 input = new 玩家输入帧(packet.前后输入, packet.左右输入,
                packet.跳跃, packet.潜行, packet.冲刺,
                packet.yRot, packet.xRot,
                packet.选中槽位,
                packet.键盘事件列表,
                packet.鼠标事件列表,
                packet.cursorX, packet.cursorY,
                packet.hitType,
                packet.hitBlockPos, packet.hitDirection,
                packet.hitX, packet.hitY, packet.hitZ,
                packet.hitInside, packet.hitEntityId
        );

        录制管理器.接收客户端输入(player.getUUID(), input);
        // 高密度朝向采样：本 tick 的渲染帧视角样本组，按 tick 顺序存入会话
        录制管理器.接收客户端鼠标样本(player.getUUID(), packet.视角样本);
    }
}
