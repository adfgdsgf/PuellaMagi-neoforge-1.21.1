package com.v2t.puellamagi.foundation.geometry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.phys.Vec3;

/** 球面上的局部方位。记录相对布局，换位置、维度或视向后仍能重新展开。 */
public record 幕位(double 方位,double 仰角,double 距离,double 倍率) {
    private static final double 最大方位=150,最大仰角=70,近=1.2,远=5,最小=.5,最大=1.55;

    public static final Codec<幕位> 编码=RecordCodecBuilder.create(b->b.group(
            Codec.doubleRange(-最大方位,最大方位).fieldOf("yaw").forGetter(幕位::方位),
            Codec.doubleRange(-最大仰角,最大仰角).fieldOf("pitch").forGetter(幕位::仰角),
            Codec.doubleRange(近,远).fieldOf("distance").forGetter(幕位::距离),
            Codec.doubleRange(最小,最大).fieldOf("scale").forGetter(幕位::倍率)).apply(b,幕位::new));

    public boolean 有效() {
        return Math.abs(方位)<=最大方位 && Math.abs(仰角)<=最大仰角 && 距离>=近 && 距离<=远 && 倍率>=最小 && 倍率<=最大;
    }

    public Vec3 位置(Vec3 原点,Vec3 右,Vec3 下,Vec3 前) {
        double a=Math.toRadians(方位),h=Math.toRadians(仰角);
        return 原点.add(前.scale(距离*Math.cos(h)*Math.cos(a)))
                .add(右.scale(距离*Math.cos(h)*Math.sin(a))).subtract(下.scale(距离*Math.sin(h)));
    }

    public 幕位 移动(double 横,double 纵) {
        return new 幕位(Math.clamp(方位+横,-最大方位,最大方位),Math.clamp(仰角+纵,-最大仰角,最大仰角),距离,倍率);
    }
    public 幕位 缩放(double 倍) { return new 幕位(方位,仰角,距离,Math.clamp(倍率*倍,最小,最大)); }
    public 幕位 推拉(double 倍) { return new 幕位(方位,仰角,Math.clamp(距离*倍,近,远),倍率); }
}
