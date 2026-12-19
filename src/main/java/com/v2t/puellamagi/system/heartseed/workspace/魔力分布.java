package com.v2t.puellamagi.system.heartseed.workspace;

import com.mojang.serialization.Codec;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.energy.能量截面;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.geometry.笔形;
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
    /** 定形只让微元退出自然回形。主动编辑照常更新它的位置、份额和归属，且不留下旧形状的锚点。 */
    public record 微元(int 组,参照 所属,Vec3 点,boolean 定形,double 份额,boolean 笔迹) {
        public 微元(int 组,参照 所属,Vec3 点,boolean 定形,double 份额){this(组,所属,点,定形,份额,false);}
        public 微元(int 组,参照 所属,Vec3 点){this(组,所属,点,false);}
        public 微元(int 组,参照 所属,Vec3 点,boolean 定形){this(组,所属,点,定形,1);}
        static boolean 份额有效(double 值) {return 值>0 && 值<=份数;}
        public double 占比() {return 份额/份数;}
        public double 覆盖(Vec3 位置) {return 覆盖(点.distanceToSqr(位置));}
        public double 覆盖(double 距离平方) {return 单份.相对密度(距离平方);}
        public double 强度(Vec3 位置) {return 覆盖(位置)*单份峰值*份额;}
        public 微元 移至(Vec3 位置) {return 安放(组,所属,位置);}
        微元 安放(int 归入,参照 目标,Vec3 位置) {return new 微元(归入,目标,位置,定形,份额,笔迹);}
        微元 分得(double 量) {return new 微元(组,所属,点,定形,量,笔迹);}
        微元 保形(boolean 保持) {return new 微元(组,所属,点,保持,份额,笔迹);}
        static 微元 新笔迹(int 组,参照 所属,Vec3 点) {return new 微元(组,所属,点,false,1,true);}
        微元 入笔(Vec3 位置) {return new 微元(组,所属,位置,定形,份额,true);}
    }
    public 魔力分布 { 各份=List.copyOf(各份); }

    static Vec3 自由点(int 序号,int 数量,double 半径) {
        // 径向从中心到外层，两个不共周期的角度填充球体，转到侧面仍有厚度。
        double t=(序号+.5)/数量,a=序号*黄金角,r=半径*pow(t,.46);
        double z=2*((序号*sqrt(2)+.5)%1)-1,横=r*sqrt(1-z*z);
        return new Vec3(横*cos(a)*1.10,横*sin(a)*.94,r*z);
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

    /** 只要这团里还有原来的笔迹，继续落笔就保留已有的走向。回成自由雾后重新从整团开始。 */
    public boolean 有笔迹(int 组) {
        for(int i=组;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组==组 && v.笔迹) return true;
        }
        return false;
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

    public boolean 存在(参照 区) {
        for(var v:各份) if(v.所属==区) return true;
        return false;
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

    public 魔力分布 逐点移动(int 组,IntPredicate 选中,java.util.function.BiFunction<Integer,Vec3,Vec3> 映射) {
        return 重排(组,各份.get(组).所属,选中,映射);
    }

    private 魔力分布 重排(int 组,参照 去向,IntPredicate 选中,UnaryOperator<Vec3> 映射) {
        return 重排(组,去向,选中,(i,p)->映射.apply(p));
    }

    private 魔力分布 重排(int 组,参照 去向,IntPredicate 选中,java.util.function.BiFunction<Integer,Vec3,Vec3> 映射) {
        var 新=new ArrayList<>(各份);
        for(int i=0;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组==组 && 选中.test(i)) 新.set(i,v.安放(组,去向,映射.apply(i,v.点)));
        }
        return new 魔力分布(新);
    }

    public 魔力分布 合流(int a,int b) {
        if(a==b || 各份.get(a).所属!=各份.get(b).所属) return this;
        int 归入=min(a,b),移出=max(a,b);
        return new 魔力分布(各份.stream().map(v->v.组==移出?
                v.安放(归入,v.所属,v.点):v).toList());
    }

    public 魔力分布 定形(int 组) {return 定形(组,i->true,true);}

    public 魔力分布 定形(int 组,IntPredicate 选中,boolean 保持) {
        ArrayList<微元> 新=null;
        for(int i=组;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组!=组 || v.定形==保持 || !选中.test(i)) continue;
            if(新==null) 新=new ArrayList<>(各份);
            新.set(i,v.保形(保持));
        }
        return 新==null?this:new 魔力分布(新);
    }

    /** 沿观察面把一团分开。两侧按实际份额分担位移，保留深度与重心，松手后的变化交给雾团回形。 */
    public 魔力分布 切分(int 组,Vec3 起,Vec3 止) {
        Vec3 d=止.subtract(起);
        if(d.length()<4) return this;
        Vec3 轴=d.normalize(),垂=new Vec3(-轴.y,轴.x,0);
        boolean 命中=false;
        int 正=-1,负=-1;
        double 正量=0,负量=0;
        for(int i=组;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组!=组) continue;
            var 差=v.点.subtract(起);
            double 位置=差.dot(轴),侧=差.dot(垂);
            if(位置>=0 && 位置<=d.length() && abs(侧)<扩散半径) 命中=true;
            if(侧>=0) {
                if(正<0) 正=i;
                正量+=v.份额;
            } else {
                if(负<0) 负=i;
                负量+=v.份额;
            }
        }
        if(!命中 || 正<0 || 负<0) return this;
        // 两侧各让开一个雾核，中央留出一个半径的间隙。
        var 偏=垂.scale(3*扩散半径/(正量+负量));
        var 新=new ArrayList<>(各份);
        for(int i=组;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组!=组) continue;
            boolean 左=v.点.subtract(起).dot(垂)>=0;
            var 点=v.点.add(偏.scale(左?负量:-正量));
            新.set(i,v.安放(左?正:负,v.所属,点));
        }
        return new 魔力分布(新);
    }

    public record 笔点(Vec3 点,double 半径) {}

    /** 按弧长分配原有魔力。鼠标采样快慢不会改变局部份量。 */
    public 魔力分布 描绘(int 组,List<笔点> 轨迹) {return 描绘(组,轨迹,笔形.圆面);}

    /** 自由雾的第一笔沿弧长重排。已经有笔迹时只从落笔点延伸，同组分摊用量，旧落点不动。 */
    public 魔力分布 描绘(int 组,List<笔点> 轨迹,笔形 笔锋) {
        if(轨迹.size()<2) return this;
        double[] 路=new double[轨迹.size()];
        for(int i=1;i<路.length;i++) 路[i]=路[i-1]+轨迹.get(i).点.distanceTo(轨迹.get(i-1).点);
        double 长=路[路.length-1];
        if(长<2) return this;
        boolean 接笔=有笔迹(组);
        int n=接笔?雾团铺展.沿线采样数(长,轨迹.getFirst().半径):数量(组);
        var 新=new ArrayList<>(各份);
        int 段=1,i=组;
        var 面=笔锋.沿线(笔形.初始,轨迹.get(1).点.subtract(轨迹.getFirst().点));
        for(int k=0;k<n;k++) {
            double t=长*(k+.5)/n;
            while(段<路.length-1 && 路[段]<t) {
                段++;
                面=笔锋.沿线(面,轨迹.get(段).点.subtract(轨迹.get(段-1).点));
            }
            var 从=轨迹.get(段-1);
            var 至=轨迹.get(段);
            double 比=(t-路[段-1])/max(1e-8,路[段]-路[段-1]);
            var 点=从.点.lerp(至.点,比);
            double 径=从.半径+(至.半径-从.半径)*比;
            var 落点=点.add(面.偏移(k,径));
            if(接笔) 新.add(微元.新笔迹(组,各份.get(组).所属,落点));
            else {
                while(各份.get(i).组!=组) i++;
                新.set(i,各份.get(i).入笔(落点));
                i++;
            }
        }
        return 接笔?雾团分配.铺开(this,组,新,k->true):new 魔力分布(新);
    }

    public static final Codec<魔力分布> 编码=分布编解码.存档;
}
