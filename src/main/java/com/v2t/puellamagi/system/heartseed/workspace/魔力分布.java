package com.v2t.puellamagi.system.heartseed.workspace;

import com.mojang.serialization.Codec;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.energy.能量截面;
import com.mojang.serialization.DataResult;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.UnaryOperator;

import static java.lang.Math.*;

/**
 * 分开记录已覆盖的位置与各处承担的份额。切开只改变归属，续画只在同组内分摊。
 * 组号为组内最小索引，追加位置不改变旧点和选择标识。
 */
public record 魔力分布(List<微元> 各份) {
    public static final int 份数=192;
    // 每个初始采样可细分。整数余数保留在原组，避免反复切分、汇合和读档产生舍入增量。
    private static final int 单位份额=1<<16;
    private static final int 总份额=份数*单位份额;
    // 每点三个整数，给有大小限制的客户端编辑包保留其余构图和协议字段的空间。
    public static final int 采样容量=2048;
    private static final int 组号位数=12;
    private static final int 组号掩码=(1<<组号位数)-1;
    /** 单点扩散和视角、笔尖、采样个数无关。 */
    public static final double 扩散半径=8;
    private static final 能量截面 单份=new 能量截面(1d/份数,扩散半径*sqrt(份数));
    public static final double 单份峰值=单份.局部面密度(0);
    private static final double 黄金角=PI*(3-sqrt(5));
    public enum 参照 { 空间, 自身 }
    public record 微元(int 组,参照 所属,Vec3 点,boolean 定形,int 份额) {
        public 微元(int 组,参照 所属,Vec3 点){this(组,所属,点,false);}
        public 微元(int 组,参照 所属,Vec3 点,boolean 定形){this(组,所属,点,定形,单位份额);}
        public double 占比() {return 份额/(double)总份额;}
        public double 相对份量() {return 份额/(double)单位份额;}
        public double 覆盖(Vec3 位置) {return 单份.局部面密度(点.distanceToSqr(位置))/单份峰值;}
        public double 强度(Vec3 位置) {return 单份.局部面密度(点.distanceToSqr(位置))*相对份量();}
        public 微元 移至(Vec3 位置) {return new 微元(组,所属,位置,定形,份额);}
        微元 分得(int 量) {return new 微元(组,所属,点,true,量);}
    }
    public 魔力分布 { 各份=List.copyOf(各份); }

    public static 魔力分布 引出() {
        var 点=new ArrayList<微元>(份数);

        for(int i=0;i<份数;i++) {
            double t=(i+.5)/份数,a=i*黄金角,r=39*pow(t,.65);
            点.add(new 微元(0,参照.空间,new Vec3(r*cos(a)*1.13,r*sin(a)*.91+4*sin(2*a)*t,0)));
        }
        return new 魔力分布(点);
    }

    public boolean 有效() {
        if(各份.size()<份数 || 各份.size()>采样容量) return false;
        long 总和=0;
        for(int i=0;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.份额<=0 || v.份额>单位份额) return false;
            总和+=v.份额;
            if(v.组<0 || v.组>i || 各份.get(v.组).组!=v.组 || 各份.get(v.组).所属!=v.所属 || 各份.get(v.组).定形!=v.定形
                    || !(v.点.lengthSqr()<=128*128)) return false;
        }
        return 总和==总份额;
    }

    public int 数量(int 组) {
        int n=0;
        for(var v:各份) if(v.组==组) n++;
        return n;
    }

    int 份额(int 组) {
        int 和=0;
        for(var v:各份) if(v.组==组) 和+=v.份额;
        return 和;
    }

    public double 占比(int 组) {return 份额(组)/(double)总份额;}

    /** 只计入参与运作的部分。同一团涂过多少笔、在工坊停留多久都不参与计算。 */
    public 能量预算 投入(参照 区,能量预算 整团) {
        return 整团.分摊(占比(区));
    }

    public double 占比(参照 区) {
        int n=0;
        for(var v:各份) if(v.所属==区) n+=v.份额;
        return n/(double)总份额;
    }

    /** 给定整团的有效供给，求同一局部位置所有重叠部分的面密度。 */
    public double 强度(参照 区,Vec3 位置,double 有效供给) {
        double 和=0;
        for(var v:各份) if(v.所属==区) 和+=v.强度(位置);
        return 和*有效供给;
    }

    public Vec3 中心(int 组) {
        Vec3 和=Vec3.ZERO;
        int 量=0;
        for(var v:各份) if(v.组==组) {
            和=和.add(v.点.scale(v.份额));
            量+=v.份额;
        }
        return 和.scale(1d/max(量,1));
    }

    public 魔力分布 重排(int 组,参照 去向,UnaryOperator<Vec3> 映射) {
        var 新=new ArrayList<>(各份);
        for(int i=0;i<各份.size();i++) {
            var v=各份.get(i);
            if(v.组==组) 新.set(i,new 微元(组,去向,映射.apply(v.点),v.定形,v.份额));
        }
        return new 魔力分布(新);
    }

    public 魔力分布 合流(int a,int b) {
        if(a==b || 各份.get(a).所属!=各份.get(b).所属) return this;
        boolean 定形=各份.get(a).定形 || 各份.get(b).定形;
        return new 魔力分布(各份.stream().map(v->v.组==a || v.组==b?
                new 微元(min(a,b),v.所属,v.点,定形,v.份额):v).toList());
    }

    public 魔力分布 定形(int 组) {
        if (各份.get(组).定形) return this;
        return new 魔力分布(各份.stream().map(v->v.组==组?new 微元(组,v.所属,v.点,true,v.份额):v).toList());
    }

    /** 自由雾在分离后按各自份量恢复近似等密度。位移按两侧份量反比分配，保留整体重心。 */
    private 魔力分布 回聚(int 原组,魔力分布 两团,int 正,int 负,Vec3 方向) {
        int n=数量(原组),m=两团.数量(正);
        var 中心=中心(原组);
        double 方差=0;
        for(var v:各份) if(v.组==原组) 方差+=v.点.distanceToSqr(中心);
        double 半径=sqrt(方差/n*2.3);
        double 比=m/(double)n;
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
            偏移和=偏移和.add(偏);
            新.set(i,v.移至(中心.add(偏)));
            k++;
        }
        var 校准=偏移和.scale(1d/n);
        for(int i=0;i<各份.size();i++) if(新.get(i).组==组)
            新.set(i,新.get(i).移至(新.get(i).点.subtract(校准)));
    }

    /** 刀必须实际划过当前团。只改被划到的这一团，其余微元保持原来的身份与位置。 */
    public 魔力分布 切分(int 组,Vec3 起,Vec3 止) {
        Vec3 d=止.subtract(起);
        if(d.length()<4) return this;
        Vec3 轴=d.normalize(),垂=new Vec3(-轴.y,轴.x,0);
        boolean 命中=false;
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
            double 分离=v.定形 ? 7 : 0;
            var 点=v.点.add(垂.scale(侧>=0?分离:-分离));
            新.set(i,new 微元(侧>=0?正:负,v.所属,点,v.定形,v.份额));
        }
        if(!命中 || 正<0 || 负<0) return this;
        var 两团=new 魔力分布(新);
        return 各份.get(组).定形 ? 两团 : 回聚(组,两团,正,负,垂);
    }

    public record 笔点(Vec3 点,double 半径) {}

    /** 按弧长分配原有魔力。鼠标采样快慢不会改变局部份量。 */
    public 魔力分布 描绘(int 组,List<笔点> 轨迹) {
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
        return new 魔力分布(新).定形(组);
    }

    // 旧稿有固定数量的坐标对。新稿把份额单独写入，坐标精度仍为幕内单位的 1/64。
    private List<Integer> 打包() {
        var 数据=new ArrayList<Integer>(各份.size()*3);
        for(var v:各份) {
            数据.add(((int)round(v.点.x*64)<<16) | ((int)round(v.点.y*64)&65535));
            数据.add(((int)round(v.点.z*64)<<16) | (v.所属==参照.自身?256:0) | (v.定形?512:0));
            数据.add((v.份额<<组号位数) | v.组);
        }
        return 数据;
    }

    private static DataResult<魔力分布> 解包(List<Integer> 数据) {
        boolean 旧稿=数据.size()==份数*2;
        int 步=旧稿?2:3;
        if(数据.size()%步!=0) return DataResult.error(()->"不完整的魔力分布");
        var 新=new ArrayList<微元>(数据.size()/步);
        for(int i=0;i<数据.size();i+=步) {
            int a=数据.get(i),b=数据.get(i+1);
            int 组=旧稿?b&255:数据.get(i+2)&组号掩码;
            int 量=旧稿?单位份额:数据.get(i+2)>>>组号位数;
            新.add(new 微元(组,(b&256)!=0?参照.自身:参照.空间,
                    new Vec3((a>>16)/64d,(short)a/64d,(b>>16)/64d),(b&512)!=0,量));
        }
        var 图=new 魔力分布(新);
        return 图.有效()?DataResult.success(图):DataResult.error(()->"无效魔力分布");
    }
    public static final Codec<魔力分布> 编码=Codec.list(Codec.INT,份数*2,采样容量*3)
            .comapFlatMap(魔力分布::解包,魔力分布::打包);
}
