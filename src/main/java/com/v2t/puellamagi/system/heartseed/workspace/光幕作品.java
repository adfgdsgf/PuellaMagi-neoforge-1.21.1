package com.v2t.puellamagi.system.heartseed.workspace;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.foundation.geometry.幕位;
import com.v2t.puellamagi.foundation.geometry.预览视角;

public record 光幕作品(魔力分布 雾,幕位 塑造,幕位 对象,double 转角,double 俯仰) {
    public static final 光幕作品 初始=new 光幕作品(魔力分布.引出(),new 幕位(-16,0,2.65,1),
            new 幕位(23,1,2.42,1),0,0);
    public static final Codec<光幕作品> 编码=RecordCodecBuilder.create(i->i.group(
            魔力分布.编码.fieldOf("mist").forGetter(光幕作品::雾),
            幕位.编码.fieldOf("shape").forGetter(光幕作品::塑造),
            幕位.编码.fieldOf("subject").forGetter(光幕作品::对象),
            Codec.doubleRange(-360,360).fieldOf("angle").forGetter(光幕作品::转角),
            Codec.doubleRange(-90,90).optionalFieldOf("pitch",0d).forGetter(光幕作品::俯仰)).apply(i,光幕作品::new));

    private static final StreamCodec<ByteBuf,幕位> 位置=ByteBufCodecs.fromCodec(幕位.编码);
    public static final StreamCodec<ByteBuf,光幕作品> 传输=StreamCodec.composite(
            分布编解码.传输,光幕作品::雾,位置,光幕作品::塑造,位置,光幕作品::对象,
            ByteBufCodecs.DOUBLE,光幕作品::转角,ByteBufCodecs.DOUBLE,光幕作品::俯仰,光幕作品::new);

    public 光幕作品 加工(魔力分布 新) { return new 光幕作品(新,塑造,对象,转角,俯仰); }
    public 预览视角 视角() {return new 预览视角(转角,俯仰);}
    public 光幕作品 转动(预览视角 角) {return new 光幕作品(雾,塑造,对象,角.横转()%360,角.俯仰());}
    public boolean 有效() { return 雾.有效() && 塑造.有效() && 对象.有效() && Math.abs(转角)<=360 && Math.abs(俯仰)<=90; }
}
