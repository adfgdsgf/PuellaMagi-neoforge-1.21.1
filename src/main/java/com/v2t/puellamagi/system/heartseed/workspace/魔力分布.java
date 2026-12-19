package com.v2t.puellamagi.system.heartseed.workspace;

import com.mojang.serialization.Codec;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.energy.能量截面;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.IntPredicate;
import java.util.function.IntToDoubleFunction;
import java.util.function.UnaryOperator;

import static java.lang.Math.*;

/**
 * 分开记录已覆盖的位置与各处承担的份额。切开只改变归属，续画只在同组内分摊。
 * 组号为组内最小索引，追加位置不改变旧点和选择标识。
 */
public record 魔力分布(List<微元> 各份) {
    public static final int 份数=192;
    public static final double 空间半径=128;
    public static final double 塑造半宽=103,塑造半高=62;
    // 一份原始采样为一个单位。分摊是连续比例，采样数量不消耗份额。
    /** 单点扩散和视角、笔尖、采样个数无关。 */
    public static final double 扩散半径=8;
    private static final 能量截面 单份=new 能量截面(1d/份数,扩散半径*sqrt(份数));
    public static final double 单份峰值=单份.局部面密度(0);
    static final double 初生半径=39;
    private static final double 黄金角=PI*(3-sqrt(5));
    public enum 参照 { 空间, 自身 }
    public record 微元(int 组,参照 所属,Vec3 点,boolean 定形,double 份额) {
        public 微元(int 组,参照 所属,Vec3 点){this(组,所属,点,false);}
        public 微元(int 组,参照 所属,Vec3 点,boolean 定形){this(组,所属,点,定形,1);}
        static boolean 份额有效(double 值) {return 值>0 && 值<=份数;}
        public double 占比() {return 份额/份数;}
        public double 覆盖(Vec3 位置) {return 覆盖(点.distanceToSqr(位置));}
        public double 覆盖(double 距离平方) {return 单份.相对密度(距离平方);}
        public double 强度(Vec3 位置) {return 覆盖(位置)*单份峰值*份额;}
        public 微元 移至(Vec3 位置) {return new 微元(组,所属,位置,定形,份额);}
        微元 分得(double 量) {return new 微元(组,所属,点,定形,量);}
    }
    public 魔力分布 { 各份=List.copyOf(各份); }

    static Vec3 自由点(int 序号,int 数量,double 半径) {
        double t=(序号+.5)/数量,a=序号*黄金角,r=半径*pow(t,.65);
        return new Vec3(r*cos(a)*1.13,r*sin(a)*.91+半径/初生半径*4*sin(2*a)*t,0);
    }

    public static 魔力分布 引出() {
        var 点=new ArrayList<微元>(份数);

        for(int i=0;i<份数;i++) 点.add(new 微元(0,参照.空间,自由点(i,份数,初生半径)));
        return new 魔力分布(点);
    }

    public boolean 有效() {
        if(各份.size()<份数) return false;
        for(int i=0;i<各份.size();i++) {
            var v=各份.get(i);
            if(!微元.份额有效(v.份额)) return false;
            if(v.组<0 || v.组>i || 各份.get(v.组).组!=v.组 || 各份.get(v.组).所属!=v.所属
                    || !(v.点.lengthSqr()<=空间半径*空间半径)) return false;
        }
        // 补偿求和，允许二进制除法带来的舍入误差。
        return abs(各份.stream().mapToDouble(微元::份额).sum()-份数)<=Math.ulp((double)份数)*8;
    }

    public int 数量(int 组) {
        int n=0;
        for(var v:各份) if(v.组==组) n++;
        return n;
    }

    double 份额(int 组) {
        return 各份.stream().filter(v->v.组==组).mapToDouble(微元::份额).sum();
    }

    public double 占比(int 组) {return min(1,份额(组)/份数);}

    /** 只计入参与运作的部分。同一团涂过多少笔、在工坊停留多久都不参与计算。 */
    public 能量预算 投入(参照 区,能量预算 整团) {
        return 整团.分摊(占比(区));
    }

    public double 占比(参照 区) {
        double 总量=各份.stream().filter(v->v.所属==区).mapToDouble(微元::份额).sum();
        return min(1,总量/份数);
    }

    /** 给定整团的有效供给，求同一局部位置所有重叠部分的面密度。 */
    public double 强度(参照 区,Vec3 位置,double 有效供给) {
        double 和=0;
        for(var v:各份) if(v.所属==区) 和+=v.强度(位置);
        return 和*有效供给;
    }

    public 魔力分布 调配(int 组,IntToDoubleFunction 倍率) {return 调配(组,i->true,倍率);}

    /** 只在选中部分内部调配，其他落点既不供给也不接收。 */
    public 魔力分布 调配(int 组,IntPredicate 选中,IntToDoubleFunction 倍率) {
        return 雾团分配.调整(this,组,选中,倍率);
    }

    /** 零影响的区域不动，靠近边缘的点也按影响程度参与总量平衡。 */
    public 魔力分布 渐变(int 组,IntToDoubleFunction 影响,double 程度) {
        return 雾团分配.渐变(this,组,影响,程度);
    }

    /** 多团重叠时，选取此处合计强度最高的一团。 */
    public int 主体(参照 区,Vec3 位置,int 排除) {
        int 最强=-1;
        double 首团强度=0;
        double[] 叠加=null;
        for(var v:各份) {
            if(v.所属!=区 || v.组==排除) continue;
            double 值=v.强度(位置);
            if(值<=0) continue;
            if(叠加==null) {
                if(最强<0 || 最强==v.组) {
                    最强=v.组;
                    首团强度+=值;
                    continue;
                }
                叠加=new double[各份.size()];
                叠加[最强]=首团强度;
            }
            叠加[v.组]+=值;
            if(叠加[v.组]>叠加[最强]) 最强=v.组;
        }
        return 最强;
    }

    /** 搬动与缩放的支点由轮廓决定。改变浓淡不移动手柄。 */
    public Vec3 形心(int 组) {
        Vec3 和=Vec3.ZERO;
        int n=0;
        for(var v:各份) if(v.组==组) {
            和=和.add(v.点);
            n++;
        }
        return n==0?Vec3.ZERO:和.scale(1d/n);
    }

    public Vec3 中心(int 组) {
        Vec3 和=Vec3.ZERO;
        double 量=0;
        for(var v:各份) if(v.组==组) {
            和=和.add(v.点.scale(v.份额));
            量+=v.份额;
        }
        return 量>0?和.scale(1/量):Vec3.ZERO;
    }

    public 魔力分布 重排(int 组,参照 去向,UnaryOperator<Vec3> 映射) {
        return 重排(组,去向,i->true,映射);
    }

    public 魔力分布 移动局部(int 组,IntPredicate 选中,UnaryOperator<Vec3> 映射) {
        return 重排(组,各份.get(组).所属,选中,映射);
    }

    private 魔力分布 重排(int 组,参照 去向,IntPredicate 选中,UnaryOperator<Vec3> 映射) {
        var 新=new ArrayList<>(各份);
        for(int i=0;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组==组 && 选中.test(i)) 新.set(i,new 微元(组,去向,映射.apply(v.点),v.定形,v.份额));
        }
        return new 魔力分布(新);
    }

    public 魔力分布 合流(int a,int b) {
        if(a==b || 各份.get(a).所属!=各份.get(b).所属) return this;
        int 归入=min(a,b),移出=max(a,b);
        return new 魔力分布(各份.stream().map(v->v.组==移出?
                new 微元(归入,v.所属,v.点,v.定形,v.份额):v).toList());
    }

    public boolean 有定形(int 组) {
        return 各份.stream().anyMatch(v->v.组==组 && v.定形);
    }

    public 魔力分布 定形(int 组) {return 定形(组,i->true,true);}

    public 魔力分布 定形(int 组,IntPredicate 选中,boolean 保持) {
        ArrayList<微元> 新=null;
        for(int i=组;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组!=组 || v.定形==保持 || !选中.test(i)) continue;
            if(新==null) 新=new ArrayList<>(各份);
            新.set(i,new 微元(组,v.所属,v.点,保持,v.份额));
        }
        return 新==null?this:new 魔力分布(新);
    }

    /** 自由雾在分离后按各自份量恢复近似等密度。位移按两侧份量反比分配，保留整体重心。 */
    private 魔力分布 回聚(int 原组,魔力分布 两团,int 正,int 负,Vec3 方向) {
        int n=数量(原组),m=两团.数量(正);
        var 中心=中心(原组);
        double 总额=份额(原组),方差=0;
        for(var v:各份) if(v.组==原组) 方差+=v.点.distanceToSqr(中心)*v.份额;
        double 半径=sqrt(方差/总额*2.3);
        double 比=min(1,两团.份额(正)/总额);
        double 正径=半径*sqrt(比),负径=半径*sqrt(1-比);
        var 左=两团.中心(正); var 右=两团.中心(负);
        double 分离=max(0,正径+负径+9-左.subtract(右).dot(方向));
        左=左.add(方向.scale(分离*(1-比)));
        右=右.subtract(方向.scale(分离*比));
        var 新=new ArrayList<>(两团.各份);
        两团.聚拢(新,正,左,正径,m);
        两团.聚拢(新,负,右,负径,n-m);
        return new 魔力分布(新);
    }

    private void 聚拢(List<微元> 新,int 组,Vec3 中心,double 半径,int n) {
        int k=0;
        Vec3 偏移和=Vec3.ZERO;
        for(int i=0;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组!=组) continue;
            double t=(k+.5)/n,a=黄金角*(k+组),r=半径*pow(t,.65);
            Vec3 偏=new Vec3(cos(a)*r,sin(a)*r,0);
            偏移和=偏移和.add(偏.scale(v.份额));
            新.set(i,v.移至(中心.add(偏)));
            k++;
        }
        var 校准=偏移和.scale(1d/份额(组));
        for(int i=0;i<各份.size();i++) if(新.get(i).组==组)
            新.set(i,新.get(i).移至(新.get(i).点.subtract(校准)));
    }

    /** 刀必须实际划过当前团。只改被划到的这一团，其余微元保持原来的身份与位置。 */
    public 魔力分布 切分(int 组,Vec3 起,Vec3 止) {
        Vec3 d=止.subtract(起);
        if(d.length()<4) return this;
        Vec3 轴=d.normalize(),垂=new Vec3(-轴.y,轴.x,0);
        boolean 命中=false;
        boolean 受约束=有定形(组) || 各份.get(组).所属==参照.自身;
        int 正=-1,负=-1;
        var 新=new ArrayList<>(各份);
        for(int i=0;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组!=组) continue;
            var 差=v.点.subtract(起);
            double 位置=差.dot(轴),侧=差.dot(垂);
            if(位置>=0 && 位置<=d.length() && abs(侧)<7) 命中=true;
            if(侧>=0 && 正<0) 正=i;
            if(侧<0 && 负<0) 负=i;
            double 分离=受约束 ? 7 : 0;
            var 点=v.点.add(垂.scale(侧>=0?分离:-分离));
            新.set(i,new 微元(侧>=0?正:负,v.所属,点,v.定形,v.份额));
        }
        if(!命中 || 正<0 || 负<0) return this;
        var 两团=new 魔力分布(新);
        return 受约束 ? 两团 : 回聚(组,两团,正,负,垂);
    }

    public record 笔点(Vec3 点,double 半径) {}

    /** 按弧长分配原有魔力。鼠标采样快慢不会改变局部份量。 */
    public 魔力分布 描绘(int 组,List<笔点> 轨迹) {return 描绘(组,轨迹,true);}

    public 魔力分布 描绘(int 组,List<笔点> 轨迹,boolean 保持) {
        if(轨迹.size()<2) return this;
        double[] 路=new double[轨迹.size()];
        for(int i=1;i<路.length;i++) 路[i]=路[i-1]+轨迹.get(i).点.distanceTo(轨迹.get(i-1).点);
        double 长=路[路.length-1];
        if(长<2) return this;
        var 新=new ArrayList<>(各份);
        int 段=1,n=数量(组),k=0;
        for(int i=0;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组!=组) continue;
            double t=长*(k+.5)/n;
            k++;
            while(段<路.length-1 && 路[段]<t) 段++;
            var 从=轨迹.get(段-1);
            var 至=轨迹.get(段);
            double 比=(t-路[段-1])/max(1e-8,路[段]-路[段-1]);
            var 点=从.点.lerp(至.点,比);
            double 角=i*黄金角;
            double 径=(从.半径+(至.半径-从.半径)*比)*sqrt((i*sqrt(2))%1);
            新.set(i,v.移至(点.add(cos(角)*径,sin(角)*径,0)));
        }
        var 图=new 魔力分布(新);
        return 保持?图.定形(组):图;
    }

    public static final Codec<魔力分布> 编码=分布编解码.存档;
}
