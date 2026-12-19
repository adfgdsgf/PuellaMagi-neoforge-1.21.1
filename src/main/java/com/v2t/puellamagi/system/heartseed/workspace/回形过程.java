package com.v2t.puellamagi.system.heartseed.workspace;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import java.util.ArrayList;

/** 起形和终稿之间共享世界时钟。中途再下笔时，选取、显示和编辑读到同一份分布。 */
public record 回形过程(魔力分布 起形,long 起刻,long 暂停刻) {
    private static final int 留形刻=3*20,总刻=20*20;
    static final StreamCodec<ByteBuf,回形过程> 传输=StreamCodec.composite(
            分布编解码.传输,回形过程::起形,ByteBufCodecs.VAR_LONG,回形过程::起刻,
            ByteBufCodecs.VAR_LONG,回形过程::暂停刻,回形过程::new);

    public 回形过程(魔力分布 起形,long 刻) {this(起形,刻,-1);}
    public boolean 暂停中() {return 暂停刻>=0;}
    public 回形过程 暂停(boolean 停,long 刻) {
        if(停==暂停中()) return this;
        return 停?new 回形过程(起形,起刻,刻):new 回形过程(起形,起刻+刻-暂停刻);
    }
    private long 经过(long 刻) {return (暂停中()?暂停刻:刻)-起刻;}
    public boolean 完成(long 刻) {return 经过(刻)>=总刻;}

    public 魔力分布 当前(魔力分布 终稿,long 刻) {
        long 已过=经过(刻);
        if(已过<=留形刻) return 起形;
        if(已过>=总刻) return 终稿;
        double t=(已过-留形刻)/(double)(总刻-留形刻);
        double 比=t*t*(3-2*t);
        var 点=new ArrayList<>(起形.各份());
        for(int i=0;i<点.size();i++) {
            var v=点.get(i);
            var 终=终稿.各份().get(i);
            if(v.equals(终)) continue;
            double 量=v.份额()==终.份额()?v.份额():v.份额()*(1-比)+终.份额()*比;
            点.set(i,new 魔力分布.微元(v.组(),v.所属(),v.点().lerp(终.点(),比),v.定形(),量));
        }
        return new 魔力分布(点);
    }
}
