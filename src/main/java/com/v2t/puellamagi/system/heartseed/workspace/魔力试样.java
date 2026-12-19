package com.v2t.puellamagi.system.heartseed.workspace;

import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.magic.魔力结构;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;

import static java.lang.Math.*;

/** 一个临时世界锚点。操作者与旁观者都只读取这份快照，抓取期间复用玩家已有的视线同步。 */
public record 魔力试样(Vec3 环心, Vec3 中心, Vec3 朝向, long 起始, long 变动刻, 试样构图 构图,
                    int 手中, double 距离, Vec3 抓取偏移,Optional<回形过程> 回形,boolean 掌上) {
    public 魔力试样(Vec3 环心,Vec3 中心,Vec3 朝向,long 起始,long 变动刻,试样构图 构图,int 手中,double 距离,Vec3 抓取偏移) {
        this(环心,中心,朝向,起始,变动刻,构图,手中,距离,抓取偏移,Optional.empty(),false);
    }

    public 魔力试样 带回形(Optional<回形过程> 过程) {
        if(过程.equals(回形)) return this;
        return new 魔力试样(环心,中心,朝向,起始,变动刻,构图,手中,距离,抓取偏移,过程,掌上);
    }

    public 魔力试样 收放(boolean 近) {
        if(近==掌上) return this;
        return new 魔力试样(环心,中心,朝向,起始,变动刻,构图,手中,距离,抓取偏移,回形,近);
    }

    public 光幕作品 此刻(long 刻) {
        var 稿=构图.光幕().orElseThrow();
        if(回形.isEmpty()) return 稿;
        var 雾=回形.get().当前(稿.雾(),刻);
        return 雾==稿.雾()?稿:稿.加工(雾);
    }

    private static final StreamCodec<ByteBuf,Optional<回形过程>> 过程编码=ByteBufCodecs.optional(回形过程.传输);
    public enum 部件 {
        花瓣(3,146,-42,2.48,-.19,110,.075,0x83e6ff),
        星核(2,96,0,3.20,.13,163,.15,0xc1faff),
        星环(1,206,43,2.13,.55,78,0,0xffcf8c);

        final int 权重;
        public final int 半径, 展径, 色;
        public final double 方位,环距,抬高,迟滞;
        部件(int 权重,int 半径,double 角度,double 环距,double 抬高,int 展径,double 迟滞,int 色) {
            this.权重=权重; this.半径=半径; this.方位=toRadians(角度); this.环距=环距; this.抬高=抬高;
            this.展径=展径; this.迟滞=迟滞; this.色=色;
        }
    }

    public record 局部(Vec3 偏移, double 比例,Vec3 另一侧) {
        public 局部(Vec3 偏移,double 比例) { this(偏移,比例,Vec3.ZERO); }
        public 局部 翻面() { return new 局部(另一侧,比例,偏移); }
    }
    public static final List<部件> 各部 = List.of(部件.values());
    public static final double 单位 = 1d/180, 最小 = .52, 最大 = 1.42;
    private static final List<能量截面> 份量 = new 能量截面(1,1)
            .分流(各部.stream().mapToInt(件 -> 件.权重).toArray());
    public static final double 活动范围=16, 最远抓取=8;

    public boolean 已展开() { return 构图.已展开(); }
    public boolean 抓取中() { return 手中>=0; }
    public 魔力试样 采用(试样构图 图) {
        return 更新(图,变动刻);
    }

    public 魔力试样 更新(试样构图 图,long 刻) {
        return new 魔力试样(环心,中心,朝向,起始,刻,图,-1,0,Vec3.ZERO,Optional.empty(),掌上);
    }

    public static 魔力试样 引出(Vec3 位置,Vec3 朝向,long 时刻) {
        var 向=朝向.normalize();
        return new 魔力试样(位置.subtract(向.scale(部件.星核.环距)),位置,向,时刻,时刻,试样构图.初始(),-1,0,Vec3.ZERO);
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
    public 局部 读取(部件 件) { return 构图.布局().get(件.ordinal()); }
    public boolean 引导中(long 现在) { return 掌上 || 手中>=0 || 现在-变动刻<7; }
    public boolean 正抓(部件 件) { return 手中==件.ordinal(); }

    public Vec3 默认位置(部件 件) {
        if (!已展开()) return 中心;
        return 环绕(件.方位,件.环距,件.抬高);
    }

    /** 部件和工具共享引出时的参照，后来走动或转头不会让它们转向观察者。 */
    public Vec3 环绕(double 方位,double 环距,double 抬高) {
        return 环心.add(朝向.scale(cos(方位)*环距)).add(右().scale(sin(方位)*环距)).subtract(下().scale(抬高));
    }

    public Vec3 位置(部件 件, Vec3 眼, Vec3 视线) {
        return 正抓(件) ? 眼.add(视线.scale(距离)).add(抓取偏移) : 放置点(件);
    }

    public Vec3 放置点(部件 件) {
        return 默认位置(件).add(转向(读取(件).偏移));
    }

    public Vec3 转向(Vec3 v) {
        return 右().scale(v.x).add(下().scale(v.y)).add(朝向.scale(v.z));
    }
    public Vec3 相对(Vec3 v) { return new Vec3(v.dot(右()),v.dot(下()),v.dot(朝向)); }

    public 魔力试样 分合(long 现在) {
        return new 魔力试样(环心,中心,朝向,起始,现在,构图.分合(),-1,0,Vec3.ZERO);
    }

    public double 半径(部件 件) {
        return (已展开()?件.展径:件.半径)*读取(件).比例*单位;
    }

    public 魔力试样 抓住(部件 件,Vec3 眼,Vec3 视线) {
        Vec3 向量=位置(件,眼,视线).subtract(眼);
        double 深度=向量.dot(视线);
        if (手中>=0 || 深度<.3 || 深度>最远抓取) return this;
        var 偏差=向量.subtract(视线.scale(深度));
        if (偏差.length()>半径(件)+.3) return this;
        return new 魔力试样(环心,中心,朝向,起始,变动刻,构图,件.ordinal(),深度,偏差);
    }

    public 魔力试样 放到(部件 件,Vec3 世界位置) {
        var 偏移=相对(世界位置.subtract(默认位置(件)));
        if (偏移.lengthSqr()<1e-12) 偏移=Vec3.ZERO;
        return 采用(构图.修改(件,new 局部(偏移,读取(件).比例,读取(件).另一侧)));
    }

    /** 握住时改变实际远近，未握住时只改变指定部件的面密度。 */
    public 魔力试样 滚动(部件 件,int 方向) {
        double 步长=exp(signum(方向)*.095);
        if (手中>=0) return new 魔力试样(环心,中心,朝向,起始,变动刻,构图,手中,
                clamp(距离/步长,1.15,最远抓取),抓取偏移);
        var 部=读取(件);
        return 采用(构图.修改(件,new 局部(部.偏移,clamp(部.比例*步长,最小,最大),部.另一侧)));
    }

    private static void 写(ByteBuf b,Vec3 v) { b.writeFloat((float)v.x).writeFloat((float)v.y).writeFloat((float)v.z); }
    private static Vec3 读(ByteBuf b) { return new Vec3(b.readFloat(),b.readFloat(),b.readFloat()); }

    public static 魔力试样 空() { return 引出(Vec3.ZERO,new Vec3(0,0,1),0); }
    public static final StreamCodec<ByteBuf,魔力试样> 编码 = StreamCodec.of((b,s) -> {
        b.writeDouble(s.中心.x).writeDouble(s.中心.y).writeDouble(s.中心.z);
        写(b,s.环心.subtract(s.中心));
        写(b,s.朝向);
        b.writeLong(s.起始).writeLong(s.变动刻).writeByte(s.手中).writeFloat((float)s.距离);
        写(b,s.抓取偏移);
        试样构图.传输.encode(b,s.构图);
        过程编码.encode(b,s.回形);
        b.writeBoolean(s.掌上);
    },b -> {
        var 中心=new Vec3(b.readDouble(),b.readDouble(),b.readDouble());
        var 环心=中心.add(读(b));
        var 朝向=读(b).normalize();
        long 起始=b.readLong(),变动刻=b.readLong();
        int 手=b.readByte();
        float 距=b.readFloat();
        var 偏移=读(b);
        return new 魔力试样(环心,中心,朝向,起始,变动刻,试样构图.传输.decode(b),手,距,偏移,过程编码.decode(b),b.readBoolean());
    });
}
