package com.v2t.puellamagi.system.heartseed.workspace;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.foundation.geometry.幕位;

public record 光幕作品(魔力分布 雾,幕位 塑造,幕位 对象,double 转角) {
    public static final 光幕作品 初始=new 光幕作品(魔力分布.引出(),new 幕位(-16,0,2.65,1),
            new 幕位(23,1,2.42,1),0);
    public static final Codec<光幕作品> 编码=RecordCodecBuilder.create(i->i.group(
            魔力分布.编码.fieldOf("mist").forGetter(光幕作品::雾),
            幕位.编码.fieldOf("shape").forGetter(光幕作品::塑造),
            幕位.编码.fieldOf("subject").forGetter(光幕作品::对象),
            Codec.doubleRange(-360,360).fieldOf("angle").forGetter(光幕作品::转角)).apply(i,光幕作品::new));

    public 光幕作品 加工(魔力分布 新) { return new 光幕作品(新,塑造,对象,转角); }
    public 光幕作品 转动(double 度) { return new 光幕作品(雾,塑造,对象,度%360); }
    public boolean 有效() { return 雾.有效() && 塑造.有效() && 对象.有效() && Math.abs(转角)<=360; }
}
