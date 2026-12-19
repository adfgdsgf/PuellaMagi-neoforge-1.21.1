package com.v2t.puellamagi.system.heartseed.workspace;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import java.util.Optional;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.foundation.geometry.幕位;
import com.v2t.puellamagi.foundation.geometry.预览视角;

public record 光幕作品(魔力分布 雾,幕位 塑造,幕位 对象,double 转角,double 俯仰,预览视角 塑造视角) {
    public 光幕作品(魔力分布 雾,幕位 塑造,幕位 对象,double 转角,double 俯仰) {
        this(雾,塑造,对象,转角,俯仰,预览视角.正面);
    }
    public static final 光幕作品 初始=new 光幕作品(魔力分布.引出(),new 幕位(-6,0,3.45,1.48),
            new 幕位(32,1,2.42,.88),0,0);
    public static final Codec<光幕作品> 编码=RecordCodecBuilder.create(i->i.group(
            魔力分布.编码.fieldOf("mist").forGetter(光幕作品::雾),
            幕位.编码.fieldOf("shape").forGetter(光幕作品::塑造),
            幕位.编码.fieldOf("subject").forGetter(光幕作品::对象),
            Codec.doubleRange(-360,360).fieldOf("angle").forGetter(光幕作品::转角),
            Codec.doubleRange(-90,90).optionalFieldOf("pitch",0d).forGetter(光幕作品::俯仰),
            预览视角.编码.optionalFieldOf("shape_view",预览视角.正面).forGetter(光幕作品::塑造视角)).apply(i,光幕作品::new));

    /** 旋转模型或移动面板时，服务端可直接沿用自己保存的魔力分布。 */
    public record 布局(幕位 塑造,幕位 对象,double 转角,double 俯仰,预览视角 塑造视角) {
        private static final StreamCodec<ByteBuf,幕位> 位置=ByteBufCodecs.fromCodec(幕位.编码);
        public static final StreamCodec<ByteBuf,布局> 传输=StreamCodec.composite(
                位置,布局::塑造,位置,布局::对象,ByteBufCodecs.DOUBLE,布局::转角,ByteBufCodecs.DOUBLE,布局::俯仰,预览视角.传输,布局::塑造视角,布局::new);
        public 光幕作品 配合(魔力分布 雾) {return new 光幕作品(雾,塑造,对象,转角,俯仰,塑造视角);}
        public boolean 有效() {return 塑造.有效() && 对象.有效() && new 预览视角(转角,俯仰).有效() && 塑造视角.有效();}
    }

    public 布局 排布() {return new 布局(塑造,对象,转角,俯仰,塑造视角);}
    public static final StreamCodec<ByteBuf,光幕作品> 传输=StreamCodec.composite(
            分布编解码.传输,光幕作品::雾,布局.传输,光幕作品::排布,(雾,位)->位.配合(雾));

    /** 只依赖已落定的草稿。任意中间预览可被限频丢弃，不需要另一端重放历史。 */
    public record 编辑(布局 排布,Optional<魔力分布> 替换) {
        public static final StreamCodec<ByteBuf,编辑> 传输=StreamCodec.composite(
                布局.传输,编辑::排布,ByteBufCodecs.optional(分布编解码.传输),编辑::替换,编辑::new);
        public 光幕作品 应用(光幕作品 原稿) {return 排布.配合(替换.orElse(原稿.雾));}
    }

    public 编辑 相对(光幕作品 原稿) {
        return new 编辑(排布(),原稿!=null && 雾==原稿.雾?Optional.empty():Optional.of(雾));
    }

    public 光幕作品 还原() { return 加工(初始.雾); }
    public 光幕作品 加工(魔力分布 新) { return new 光幕作品(新,塑造,对象,转角,俯仰,塑造视角); }
    public 预览视角 视角() {return new 预览视角(转角,俯仰);}
    public 光幕作品 转动(预览视角 角) {return new 光幕作品(雾,塑造,对象,角.横转()%360,角.俯仰(),塑造视角);}
    public 光幕作品 转动塑造(预览视角 角) {return new 光幕作品(雾,塑造,对象,转角,俯仰,角);}
    public boolean 有效() { return 雾.有效() && 排布().有效(); }
}
