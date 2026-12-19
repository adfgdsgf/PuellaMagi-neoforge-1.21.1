package com.v2t.puellamagi.system.heartseed.workspace;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.function.Function;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力试样.*;

/** 每一笔独立保存于试样坐标内。端点引用部件时，由沿线弧长分摊两端位移。 */
public record 空间笔迹(int 首,int 尾,List<Vec3> 轨迹) {
    public static final int 采样数=96, 每稿笔数=32;
    public static final int 自由=-1;
    private static final Codec<Integer> 端=Codec.intRange(自由,各部.size()-1);
    public static final Codec<空间笔迹> 编码=RecordCodecBuilder.create(i->i.group(
            端.fieldOf("a").forGetter(空间笔迹::首),
            端.fieldOf("b").forGetter(空间笔迹::尾),
            Codec.list(Vec3.CODEC,2,采样数).fieldOf("points").forGetter(空间笔迹::轨迹)).apply(i,空间笔迹::new));

    public 空间笔迹 { 轨迹=List.copyOf(轨迹); }

    public boolean 有效() {
        return 首>=自由 && 首<各部.size() && 尾>=自由 && 尾<各部.size()
                && 轨迹.size()>=2 && 轨迹.size()<=采样数
                && 轨迹.stream().allMatch(v->v.lengthSqr()<=活动范围*活动范围);
    }

    public List<Vec3> 形状(Function<部件,Vec3> 局部位置) {
        if (首==自由 && 尾==自由) return 轨迹;
        var 左=首==自由 ? Vec3.ZERO : 局部位置.apply(各部.get(首)).subtract(轨迹.getFirst());
        var 右=尾==自由 ? Vec3.ZERO : 局部位置.apply(各部.get(尾)).subtract(轨迹.getLast());
        double[] 路=new double[轨迹.size()];
        for (int i=1;i<路.length;i++) 路[i]=路[i-1]+轨迹.get(i).distanceTo(轨迹.get(i-1));
        double 长=路[路.length-1];
        var 点=new java.util.ArrayList<Vec3>(路.length);
        for (int i=0;i<路.length;i++)
            点.add(轨迹.get(i).add(左.lerp(右,长>1e-8?路[i]/长:i/(路.length-1d))));
        return 点;
    }
}
