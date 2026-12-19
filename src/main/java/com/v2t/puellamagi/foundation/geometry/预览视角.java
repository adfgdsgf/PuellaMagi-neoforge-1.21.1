package com.v2t.puellamagi.foundation.geometry;

import org.joml.Quaternionf;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import static java.lang.Math.*;

/** 观察者坐标中，右、下、朝向观察者分别是 XYZ 正方向。拖动正面时始终跟随指针。 */
public record 预览视角(double 横转,double 俯仰) {
    public static final 预览视角 正面=new 预览视角(0,0);

    public static final Codec<预览视角> 编码=RecordCodecBuilder.create(i->i.group(
            Codec.doubleRange(-360,360).fieldOf("yaw").forGetter(预览视角::横转),
            Codec.doubleRange(-90,90).fieldOf("pitch").forGetter(预览视角::俯仰)).apply(i,预览视角::new));
    public static final StreamCodec<ByteBuf,预览视角> 传输=StreamCodec.composite(
            ByteBufCodecs.DOUBLE,预览视角::横转,ByteBufCodecs.DOUBLE,预览视角::俯仰,预览视角::new);
    public boolean 有效() {return abs(横转)<=360 && abs(俯仰)<=90;}

    public 预览视角 拖动(double dx,double dy,double 一圈) {
        return new 预览视角((横转+360*dx/一圈)%360,clamp(俯仰+360*dy/一圈,-90,90));
    }

    public 预览视角 靠近(预览视角 目标,double 比) {
        return new 预览视角(横转+IEEEremainder(目标.横转-横转,360)*比,俯仰+(目标.俯仰-俯仰)*比);
    }

    public Quaternionf 旋转() {
        return new Quaternionf().rotationXYZ((float)-toRadians(俯仰),(float)toRadians(横转),0);
    }
}
