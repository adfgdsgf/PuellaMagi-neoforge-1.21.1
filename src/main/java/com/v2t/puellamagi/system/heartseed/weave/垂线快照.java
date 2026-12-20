package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.线体分割.原端;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import java.util.List;

/** 断口不再连接两端。原线编号与保留下来的原端一起标识一截可独立选中的材料。 */
public record 垂线快照(List<残段> 各段) {
    public static final 垂线快照 空=new 垂线快照(List.of());
    public 垂线快照 { 各段=List.copyOf(各段); }

    public record 标识(int 编号,原端 端,long 断裂刻) {}
    public record 残段(标识 来源,悬丝.挂点 固定,int 股数,double 半径,材料帧 形状) {
        public 残段 {
            if(来源.编号()<=0 || 来源.端()==原端.无 || 股数<=0 || !(半径>0 && Double.isFinite(半径))
                    || 形状.点().size()<2) throw new IllegalArgumentException("无效的断线段");
        }
        private void 写入(FriendlyByteBuf b) {
            b.writeVarInt(来源.编号());
            b.writeEnum(来源.端());
            b.writeLong(来源.断裂刻());
            固定.写入(b);
            b.writeVarInt(股数);
            b.writeDouble(半径);
            形状.写入(b);
        }
        private static 残段 读取(FriendlyByteBuf b) {
            var id=new 标识(b.readVarInt(),b.readEnum(原端.class),b.readLong());
            var anchor=悬丝.挂点.读取(b);
            return new 残段(id,anchor,b.readVarInt(),b.readDouble(),材料帧.读取(b));
        }
    }
    public static final StreamCodec<FriendlyByteBuf,垂线快照> CODEC=StreamCodec.of(
            (b,v) -> b.writeCollection(v.各段,(out,part) -> part.写入(out)),
            b -> new 垂线快照(b.readList(残段::读取)));
}
