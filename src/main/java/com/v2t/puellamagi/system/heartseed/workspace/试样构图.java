package com.v2t.puellamagi.system.heartseed.workspace;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力试样.*;

/** 可带走的部分。位置用本地轴表达，世界坐标、手势、操作者和时间均不进入预设。 */
public record 试样构图(boolean 已展开,List<局部> 布局,List<空间笔迹> 笔迹,Optional<光幕作品> 光幕) {
    public 试样构图(boolean 展开,List<局部> 布局,List<空间笔迹> 笔迹) {
        this(展开,布局,笔迹,Optional.empty());
    }

    public static 试样构图 创作(光幕作品 作品) {
        return new 试样构图(false,List.of(),List.of(),Optional.of(作品));
    }
    private static final Codec<局部> 部位=RecordCodecBuilder.create(i->i.group(
            Vec3.CODEC.fieldOf("offset").forGetter(局部::偏移),
            Codec.doubleRange(最小,最大).fieldOf("scale").forGetter(局部::比例),
            Vec3.CODEC.optionalFieldOf("other",Vec3.ZERO).forGetter(局部::另一侧)).apply(i,局部::new));
    public static final Codec<试样构图> 编码=RecordCodecBuilder.create(i->i.group(
            Codec.BOOL.fieldOf("open").forGetter(试样构图::已展开),
            Codec.list(部位,0,各部.size()).fieldOf("parts").forGetter(试样构图::布局),
            Codec.list(空间笔迹.编码,0,空间笔迹.每稿笔数).optionalFieldOf("lines",List.of()).forGetter(试样构图::笔迹),
            光幕作品.编码.optionalFieldOf("studio").forGetter(试样构图::光幕)
    ).apply(i,试样构图::new));

    private static final StreamCodec<ByteBuf,试样构图> 旧样品=ByteBufCodecs.fromCodec(编码);
    static final StreamCodec<ByteBuf,试样构图> 传输=StreamCodec.of((b,图)->{
        b.writeBoolean(图.光幕.isPresent());
        if(图.光幕.isPresent()) 光幕作品.传输.encode(b,图.光幕.get());
        else 旧样品.encode(b,图);
    },b->b.readBoolean()?创作(光幕作品.传输.decode(b)):旧样品.decode(b));

    public 试样构图 {
        if (光幕.isPresent()? !布局.isEmpty() || !笔迹.isEmpty() : 布局.size()!=各部.size())
            throw new IllegalArgumentException("作品布局不匹配");
        布局=List.copyOf(布局);
        笔迹=List.copyOf(笔迹);
    }

    public static 试样构图 初始() {
        return new 试样构图(false,各部.stream().map(件->new 局部(Vec3.ZERO,1)).toList(),List.of());
    }

    public 试样构图 修改(部件 件,局部 值) {
        var 新=new ArrayList<>(布局);
        新.set(件.ordinal(),值);
        return new 试样构图(已展开,新,笔迹);
    }

    public 试样构图 分合() {
        return new 试样构图(!已展开,布局.stream().map(局部::翻面).toList(),笔迹);
    }

    public 试样构图 添加(空间笔迹 笔) {
        if (!笔.有效() || 笔迹.size()>=空间笔迹.每稿笔数) return this;
        var 新=new ArrayList<>(笔迹);
        新.add(笔);
        return new 试样构图(已展开,布局,新);
    }
}
