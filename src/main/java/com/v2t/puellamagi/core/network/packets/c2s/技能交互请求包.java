package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.input.拖动输入;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.system.development.运用入口;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record 技能交互请求包(ResourceLocation 技能, 技能交互 操作, int 目标, 拖动输入 速度) implements CustomPacketPayload {
    public 技能交互请求包(ResourceLocation skill, 技能交互 input) { this(skill, input, 0, 拖动输入.空); }
    public static 技能交互请求包 拖动(ResourceLocation skill, int target, 拖动输入 speed) {
        return new 技能交互请求包(skill, 技能交互.拖动, target, speed);
    }

    public static final Type<技能交互请求包> TYPE = new Type<>(资源工具.本mod("c2s/skill_interact"));
    @Override public Type<技能交互请求包> type() { return TYPE; }

    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceLocation(技能);
        buf.writeEnum(操作);
        if (操作 == 技能交互.拖动 || 操作.槽位组合()) buf.writeVarInt(目标);
        if (操作 == 技能交互.拖动) {
            buf.writeVec3(速度.力度());
            buf.writeDouble(速度.转角());
            buf.writeFloat((float)速度.响应());
        }
    }

    public static 技能交互请求包 decode(FriendlyByteBuf buf) {
        var skill = buf.readResourceLocation();
        var input = buf.readEnum(技能交互.class);
        int target = input == 技能交互.拖动 || input.槽位组合() ? buf.readVarInt() : 0;
        return new 技能交互请求包(skill,input,target,input == 技能交互.拖动 ? new 拖动输入(buf.readVec3(),buf.readDouble(),buf.readFloat()) : 拖动输入.空);
    }

    public static void handle(技能交互请求包 packet, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer p) 运用入口.交互(p, packet.技能, packet.操作, packet.目标, packet.速度);
    }
}
