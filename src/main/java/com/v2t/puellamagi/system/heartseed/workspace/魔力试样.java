package com.v2t.puellamagi.system.heartseed.workspace;

import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.magic.魔力结构;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;

/** 一个临时世界锚点。操作者与旁观者都只读取这份快照，抓取期间复用玩家已有的视线同步。 */
public record 魔力试样(Vec3 中心, Vec3 朝向, long 起始, long 变动刻, boolean 已展开,
                   List<局部> 布局, int 手中, double 距离, Vec3 抓取偏移) {
    public enum 部件 {
        花瓣(3,146,-284,72,110,.075,0x83e6ff),
        星核(2,96,0,-13,163,.15,0xc1faff),
        星环(1,206,277,-89,78,0,0xffcf8c);

        final int 权重;
        public final int 半径, 展横, 展纵, 展径, 色;
        public final double 迟滞;
        部件(int 权重,int 半径,int 展横,int 展纵,int 展径,double 迟滞,int 色) {
            this.权重=权重; this.半径=半径; this.展横=展横; this.展纵=展纵;
            this.展径=展径; this.迟滞=迟滞; this.色=色;
        }
    }

    public record 局部(Vec3 偏移, double 比例) {}
    public static final List<部件> 各部 = List.of(部件.values());
    public static final double 单位 = 1d/180, 最小 = .52, 最大 = 1.42;
    private static final List<能量截面> 份量 = new 能量截面(1,1)
            .分流(各部.stream().mapToInt(件 -> 件.权重).toArray());
    public static final 魔力试样 空 = 引出(Vec3.ZERO, new Vec3(0,0,1), 0);

    public 魔力试样 {
        布局=List.copyOf(布局);
    }

    public static 魔力试样 引出(Vec3 位置,Vec3 朝向,long 时刻) {
        return new 魔力试样(位置,朝向.normalize(),时刻,时刻,false,
                各部.stream().map(件 -> new 局部(Vec3.ZERO,1)).toList(),-1,0,Vec3.ZERO);
    }

    public static 能量截面 截面(部件 件,double 比例) {
        return 份量.get(件.ordinal()).展至(件.半径*clamp(比例,最小,最大));
    }

    public static double 亮度(部件 件,double 比例) {
        return new 魔力结构(截面(件,比例),1).相对亮度(截面(件,1).面密度());
    }

    /** 当视线竖直，使用固定横轴避免退化。 */
    public Vec3 右() {
        return abs(朝向.y)>.9999 ? new Vec3(1,0,0) : 朝向.cross(new Vec3(0,1,0)).normalize();
    }
    public Vec3 下() { return 朝向.cross(右()).normalize(); }
    public 局部 读取(部件 件) { return 布局.get(件.ordinal()); }
    public boolean 引导中(long 现在) { return 手中>=0 || 现在-变动刻<7; }
    public boolean 正抓(部件 件) { return 手中==件.ordinal(); }

    public Vec3 默认位置(部件 件) {
        if (!已展开) return 中心;
        return 中心.add(右().scale(单位*件.展横)).add(下().scale(单位*件.展纵));
    }

    public Vec3 位置(部件 件, Vec3 眼, Vec3 视线) {
        return 正抓(件) ? 眼.add(视线.scale(距离)).add(抓取偏移)
                : 默认位置(件).add(读取(件).偏移);
    }

    public 魔力试样 分合(long 现在) {
        return new 魔力试样(中心,朝向,起始,现在,!已展开,布局.stream().map(部 -> new 局部(Vec3.ZERO,部.比例)).toList(),
                -1,0,Vec3.ZERO);
    }

    public 魔力试样 抓住(部件 件,Vec3 眼,Vec3 视线) {
        Vec3 向量=位置(件,眼,视线).subtract(眼);
        double 深度=向量.dot(视线);
        if (手中>=0 || 深度<.3 || 深度>最远抓取) return this;
        var 偏差=向量.subtract(视线.scale(深度));
        if (偏差.length()>件.半径*单位*读取(件).比例+1) return this;
        return new 魔力试样(中心,朝向,起始,变动刻,已展开,布局,件.ordinal(),深度,偏差);
    }

    public static final double 最远抓取=8;
    public 魔力试样 松手(Vec3 眼, Vec3 视线) {
        if (手中<0) return this;
        var 件=各部.get(手中);
        var 偏移=位置(件,眼,视线).subtract(默认位置(件));
        if (偏移.length()<.14) 偏移=Vec3.ZERO;
        var 新=new ArrayList<>(布局);
        新.set(手中,new 局部(偏移,读取(件).比例));
        return new 魔力试样(中心,朝向,起始,变动刻,已展开,新,-1,0,Vec3.ZERO);
    }

    /** 握住时改变实际远近，未握住时只改变指定部件的面密度。 */
    public 魔力试样 滚动(部件 件,int 方向) {
        double 步长=exp(signum(方向)*.095);
        if (手中>=0) return new 魔力试样(中心,朝向,起始,变动刻,已展开,布局,手中,
                clamp(距离/步长,1.15,最远抓取),抓取偏移);
        var 部=读取(件);
        var 新=new ArrayList<>(布局);
        新.set(件.ordinal(),new 局部(部.偏移,clamp(部.比例*步长,最小,最大)));
        return new 魔力试样(中心,朝向,起始,变动刻,已展开,新,-1,0,Vec3.ZERO);
    }

    private static void 写(ByteBuf b,Vec3 v) { b.writeFloat((float)v.x).writeFloat((float)v.y).writeFloat((float)v.z); }
    private static Vec3 读(ByteBuf b) { return new Vec3(b.readFloat(),b.readFloat(),b.readFloat()); }

    public static final StreamCodec<ByteBuf,魔力试样> 编码 = StreamCodec.of((b,s) -> {
        b.writeDouble(s.中心.x).writeDouble(s.中心.y).writeDouble(s.中心.z);
        写(b,s.朝向);
        b.writeLong(s.起始).writeLong(s.变动刻).writeBoolean(s.已展开).writeByte(s.手中).writeFloat((float)s.距离);
        写(b,s.抓取偏移);
        for (var 件:s.布局) {
            写(b,件.偏移);
            b.writeFloat((float)件.比例);
        }
    },b -> {
        var 中心=new Vec3(b.readDouble(),b.readDouble(),b.readDouble());
        var 朝向=读(b);
        long 起始=b.readLong(),变动刻=b.readLong();
        boolean 分=b.readBoolean();
        int 手=b.readByte();
        float 距=b.readFloat();
        var 偏移=读(b);
        var 布局=new ArrayList<局部>(各部.size());
        for(var 件:各部) 布局.add(new 局部(读(b),b.readFloat()));
        return new 魔力试样(中心,朝向,起始,变动刻,分,布局,手,距,偏移);
    });
}
