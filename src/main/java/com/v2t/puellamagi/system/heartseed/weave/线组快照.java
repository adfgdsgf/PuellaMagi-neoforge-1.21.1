package com.v2t.puellamagi.system.heartseed.weave;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

public record 线组快照(List<条目> 各线, boolean 操纵中) {
    public 线组快照(List<条目> lines) { this(lines,true); }
    public record 条目(int 编号, 丝线快照 轨迹, boolean 甩动中) {
        public 条目(int id, 丝线快照 frame) { this(id, frame, false); }
    }
    public 线组快照 { 各线 = List.copyOf(各线); }
    public static final 线组快照 准备 = new 线组快照(List.of(new 条目(0,丝线快照.准备)));
    public 丝线快照 当前() { return 各线.getLast().轨迹; }
    public static final StreamCodec<FriendlyByteBuf,线组快照> CODEC = StreamCodec.ofMember(线组快照::写入,线组快照::读取);

    private void 写入(FriendlyByteBuf buf) {
        buf.writeBoolean(操纵中);
        buf.writeVarInt(各线.size());
        for (var entry : 各线) {
            buf.writeVarInt(entry.编号);
            丝线快照.CODEC.encode(buf,entry.轨迹);
            buf.writeBoolean(entry.甩动中);
        }
    }

    private static 线组快照 读取(FriendlyByteBuf buf) {
        boolean active = buf.readBoolean();
        int count = buf.readVarInt();
        if (count < 1 || count > buf.readableBytes()) throw new IllegalArgumentException("Invalid thread count");
        var list = new ArrayList<条目>(count);
        for (int i = 0; i < count; i++) list.add(new 条目(buf.readVarInt(),丝线快照.CODEC.decode(buf),buf.readBoolean()));
        return new 线组快照(list,active);
    }
}
