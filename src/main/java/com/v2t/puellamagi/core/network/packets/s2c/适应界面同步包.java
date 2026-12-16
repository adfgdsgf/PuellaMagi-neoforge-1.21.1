package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.adaptation.客户端适应界面缓存;
import com.v2t.puellamagi.api.adaptation.适应快照;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** 服务端向本人发送的已发现适应状态完整快照。 */
public final class 适应界面同步包 implements CustomPacketPayload {
    public static final Type<适应界面同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/adaptation_screen"));

    @Override
    public Type<适应界面同步包> type() {
        return TYPE;
    }
    private final List<客户端适应界面缓存.条目> 条目;

    public 适应界面同步包(List<客户端适应界面缓存.条目> 条目) { this.条目 = List.copyOf(条目); }
    public List<客户端适应界面缓存.条目> 获取条目() { return 条目; }

    public static void encode(适应界面同步包 包, FriendlyByteBuf 缓冲) {
        缓冲.writeVarInt(包.条目.size());
        for (var 条目 : 包.条目) {
            缓冲.writeResourceLocation(条目.现象ID());
            缓冲.writeUtf(条目.现象名称键());
            缓冲.writeVarInt(条目.级别());
            写状态(缓冲, 条目.状态());
            缓冲.writeBoolean(条目.可探索());
            缓冲.writeBoolean(条目.运行中());
            缓冲.writeVarInt(条目.成果列表().size());
            for (var 成果 : 条目.成果列表()) {
                缓冲.writeResourceLocation(成果.ID());
                缓冲.writeUtf(成果.名称键());
                缓冲.writeUtf(成果.描述键());
                缓冲.writeBoolean(成果.已启用());
                缓冲.writeDouble(成果.进度());
                缓冲.writeBoolean(成果.可调());
                缓冲.writeDouble(成果.轮数());
                缓冲.writeDouble(成果.每刻变化());
            }
        }
    }

    public static 适应界面同步包 decode(FriendlyByteBuf 缓冲) {
        int 数量 = 缓冲.readVarInt();
        if (数量 < 0 || 数量 > 4096) throw new IllegalArgumentException("适应条目数量无效");
        List<客户端适应界面缓存.条目> 条目 = new ArrayList<>(数量);
        for (int i = 0; i < 数量; i++) {
            ResourceLocation ID = 缓冲.readResourceLocation();
            String 名称键 = 缓冲.readUtf(256);
            int 级别 = 缓冲.readVarInt();
            适应快照 状态 = 读状态(缓冲, ID);
            boolean 可探索 = 缓冲.readBoolean();
            boolean 运行中 = 缓冲.readBoolean();
            int 成果数 = 缓冲.readVarInt();
            if (成果数 < 0 || 成果数 > 4096) throw new IllegalArgumentException("适应成果数量无效");
            List<客户端适应界面缓存.成果> 成果 = new ArrayList<>(成果数);
            for (int j = 0; j < 成果数; j++) 成果.add(new 客户端适应界面缓存.成果(
                    缓冲.readResourceLocation(), 缓冲.readUtf(256), 缓冲.readUtf(256),
                    缓冲.readBoolean(), 缓冲.readDouble(), 缓冲.readBoolean(), 缓冲.readDouble(), 缓冲.readDouble()));
            条目.add(new 客户端适应界面缓存.条目(ID, 名称键, 级别, 状态, 成果, 可探索, 运行中));
        }
        return new 适应界面同步包(条目);
    }

    private static void 写状态(FriendlyByteBuf buf, 适应快照 s) {
        写可空ID(buf, s.当前路线ID());
        写ID集合(buf, s.已完成路线());
        buf.writeVarInt(s.路线完成次数().size());
        s.路线完成次数().forEach((id, count) -> { buf.writeResourceLocation(id); buf.writeVarInt(count); });
        buf.writeVarInt(s.已完成总轮数());
        buf.writeVarInt(s.当前转动等级());
        写ID集合(buf, s.已获得方向());
        buf.writeNbt(s.已完成成果状态());
        buf.writeNbt(s.过程状态());
        写ID集合(buf, s.已获得成果());
        写ID集合(buf, s.已禁用成果());
        buf.writeVarLong(s.本轮目标时长()); buf.writeVarLong(s.本轮已用时间());
        buf.writeDouble(s.已提交最高DPS()); buf.writeDouble(s.待提交最高DPS());
        写可空ID(buf, s.玩家方向());
        buf.writeVarInt(s.进行中路线().size());
        s.进行中路线().forEach((id, 状态) -> {
            buf.writeResourceLocation(id);
            写可空ID(buf, 状态.锁定方向());
            buf.writeVarLong(状态.本轮目标时长());
            buf.writeVarLong(状态.本轮已用时间());
            buf.writeNbt(状态.过程状态());
        });
    }

    private static 适应快照 读状态(FriendlyByteBuf buf, ResourceLocation id) {
        ResourceLocation 路线 = 读可空ID(buf);
        Set<ResourceLocation> 已完成路线 = 读ID集合(buf);
        int 次数 = 限制数量(buf.readVarInt());
        Map<ResourceLocation, Integer> 路线次数 = new LinkedHashMap<>();
        for (int i = 0; i < 次数; i++) 路线次数.put(buf.readResourceLocation(), buf.readVarInt());
        int 现象轮数 = Math.max(0, buf.readVarInt());
        int 转动等级 = Math.max(0, buf.readVarInt());
        Set<ResourceLocation> 已获方向 = 读ID集合(buf);
        var 成果状态 = buf.readNbt(); var 过程状态 = buf.readNbt();
        Set<ResourceLocation> 已获 = 读ID集合(buf); Set<ResourceLocation> 已禁 = 读ID集合(buf);
        long 目标 = buf.readVarLong(), 已用 = buf.readVarLong();
        double 已交Dps = buf.readDouble(), 待交Dps = buf.readDouble();
        ResourceLocation 方向 = 读可空ID(buf);
        int 进行中数量 = 限制数量(buf.readVarInt());
        Map<ResourceLocation, com.v2t.puellamagi.api.adaptation.适应路线状态> 进行中 = new LinkedHashMap<>();
        for (int i = 0; i < 进行中数量; i++) {
            ResourceLocation 路线ID = buf.readResourceLocation();
            ResourceLocation 锁定方向 = 读可空ID(buf);
            long 目标时长 = buf.readVarLong();
            long 已用时间 = buf.readVarLong();
            var 路线过程 = buf.readNbt();
            进行中.put(路线ID, new com.v2t.puellamagi.api.adaptation.适应路线状态(
                    路线ID, 锁定方向, 目标时长, 已用时间,
                    路线过程 == null ? new net.minecraft.nbt.CompoundTag() : 路线过程));
        }
        return new 适应快照(id, 路线, 已完成路线, 路线次数,
                成果状态 == null ? new net.minecraft.nbt.CompoundTag() : 成果状态,
                过程状态 == null ? new net.minecraft.nbt.CompoundTag() : 过程状态,
                已获, 已禁, 目标, 已用, 已交Dps, 待交Dps, 方向, 进行中, 现象轮数, 转动等级, 已获方向);
    }

    private static void 写ID集合(FriendlyByteBuf buf, Set<ResourceLocation> ids) {
        buf.writeVarInt(ids.size()); ids.forEach(buf::writeResourceLocation);
    }
    private static Set<ResourceLocation> 读ID集合(FriendlyByteBuf buf) {
        int n = 限制数量(buf.readVarInt()); Set<ResourceLocation> ids = new LinkedHashSet<>();
        for (int i = 0; i < n; i++) ids.add(buf.readResourceLocation()); return ids;
    }
    private static int 限制数量(int n) {
        if (n < 0 || n > 4096) throw new IllegalArgumentException("适应数据数量无效"); return n;
    }
    private static void 写可空ID(FriendlyByteBuf buf, ResourceLocation id) {
        buf.writeBoolean(id != null); if (id != null) buf.writeResourceLocation(id);
    }
    private static ResourceLocation 读可空ID(FriendlyByteBuf buf) {
        return buf.readBoolean() ? buf.readResourceLocation() : null;
    }
    public static void handle(适应界面同步包 包, IPayloadContext 上下文) {
        客户端处理.应用(包);
    }

    private static class 客户端处理 {
        private static void 应用(适应界面同步包 包) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            long 客户端游戏刻 = level == null ? 0L : level.getGameTime();
            客户端适应界面缓存.更新(包.条目, 客户端游戏刻);
        }
    }
}
