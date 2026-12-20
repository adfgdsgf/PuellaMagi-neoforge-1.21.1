package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/** 一个物体的局部接触域。各球只描述轮廓，不持有质量、速度或独立实体。 */
public final class 球组 {
    /** 半径沿承重轴 Y。常态三轴等长，受压时横向可铺开。 */
    public record 球(Vec3 偏移,double 半径,double 横径) {
        public 球(Vec3 偏移,double 半径) {this(偏移,半径,半径);}
        public 球 {
            if (!(半径>0 && 横径>0 && Double.isFinite(横径+半径+偏移.lengthSqr()))) throw new IllegalArgumentException("无效球体");
        }
        public AABB 范围() { return new AABB(偏移,偏移).inflate(横径,半径,横径); }

        public boolean 相交(Vec3 点,AABB 盒) {
            if(横径==半径) return 球形表面.相交(点,半径,盒);
            var 差=球体扫掠.离盒向量(点,盒);
            return 差.horizontalDistanceSqr()/(横径*横径)+差.y*差.y/(半径*半径)<1;
        }

        /** 在单位球空间求交，再把接触点和法向还原到世界空间。 */
        public 射线球体相交.相交结果 求交(Vec3 点,Vec3 从,Vec3 到,double 外径) {
            if(横径==半径) return 射线球体相交.检测线段与球相交(从,到,点,半径+外径);
            double 横=1/(横径+外径),竖=1/(半径+外径);
            var 交=射线球体相交.检测线段与球相交(从.subtract(点).multiply(横,竖,横),
                    到.subtract(点).multiply(横,竖,横),Vec3.ZERO,1);
            if(!交.相交()) return 交;
            return new 射线球体相交.相交结果(true,交.参数t(),从.lerp(到,交.参数t()),
                    交.球面法向().multiply(横,竖,横).normalize());
        }
    }

    private final List<球> 各球;
    private final AABB 局部范围;
    private final double[] 占比;
    private final int 哈希;

    public 球组(List<球> 列表) {this(列表,null);}

    /** 每个样本代表的弧长或面积份额。加密采样不增加实际份量。 */
    球组(List<球> 列表,double[] 权重) {this(列表,权重,false);}
    private 球组(List<球> 列表,double[] 权重,boolean 已归一) {
        各球=List.copyOf(列表);
        var 盒=各球.getFirst().范围();
        for(var 球:各球) 盒=盒.minmax(球.范围());
        局部范围=盒;
        if(已归一) 占比=权重;
        else {
            占比=new double[各球.size()];
            double 总和=权重==null?0:java.util.Arrays.stream(权重).sum();
            for(int i=0;i<占比.length;i++) 占比[i]=总和>0?权重[i]/总和:1.0/占比.length;
        }
        哈希=31*各球.hashCode()+java.util.Arrays.hashCode(占比);
    }

    public static 球组 单球(double 半径) {return new 球组(List.of(new 球(Vec3.ZERO,半径)));}
    @Override public boolean equals(Object obj) { return obj instanceof 球组 另 && 各球.equals(另.各球) && java.util.Arrays.equals(占比,另.占比); }
    @Override public int hashCode() { return 哈希; }
    public List<球> 各球() {return 各球;}
    /** 使用轮廓的采样顺序定位。局部空间中的曲线、折面不一定经过首尾连线。 */
    public int 最近样本(Vec3 局部) {
        int 近=0;
        for(int i=1;i<各球.size();i++)
            if(各球.get(i).偏移.distanceToSqr(局部)<各球.get(近).偏移.distanceToSqr(局部)) 近=i;
        return 近;
    }
    public Vec3 样本位置(double 比例) {
        double 序=Math.clamp(比例,0,1)*(各球.size()-1);
        int 前=(int)序;
        return 各球.get(前).偏移.lerp(各球.get((int)Math.ceil(序)).偏移,序-前);
    }

    public double 占比(int i) {return 占比[i];}
    /** 仅移动材料样本。弧长、面积分配由原始造型决定，受挤后不会重新均分。 */
    public 球组 移点(Vec3[] 偏移) {return 变形(偏移,null);}
    public 球组 变形(Vec3[] 偏移,double[] 半径) {return 变形(偏移,半径,半径);}
    public 球组 变形(Vec3[] 偏移,double[] 半径,double[] 横径) {
        if (偏移.length!=各球.size()) throw new IllegalArgumentException("样本数量不一致");
        var 新=new java.util.ArrayList<球>(偏移.length);
        for(int i=0;i<偏移.length;i++) 新.add(new 球(偏移[i],半径==null?各球.get(i).半径:半径[i],横径==null?各球.get(i).横径:横径[i]));
        return new 球组(新,占比,true);
    }

    public AABB 范围(Vec3 中心) {return 局部范围.move(中心);}

    /** 每个材料样本都要能从来源直达。空心轮廓的内部不占空间。 */
    public boolean 可直达(碰撞场景 场景,Vec3 来源,Vec3 中心,double 距离) {
        return 各球.stream().allMatch(球->点可达(场景,来源,中心.add(球.偏移),距离));
    }

    public static boolean 点可达(碰撞场景 场景,Vec3 来源,Vec3 点,double 距离) {
        return 来源.distanceToSqr(点)<=距离*距离 && 场景.首个(来源,点).isEmpty();
    }

    public boolean 相交(Vec3 中心,AABB 盒) {
        if (!范围(中心).intersects(盒)) return false;
        var 局部=盒.move(中心.reverse());
        for(var 球:各球) if (球.相交(球.偏移,局部)) return true;
        return false;
    }

    public 射线球体相交.相交结果 首碰(Vec3 中心,Vec3 从,Vec3 到,double 半径) {
        var 近=射线球体相交.相交结果.未相交;
        if (!范围(中心).inflate(半径+1e-8).intersects(new AABB(从,到))) return 近;
        for(var 球:各球) {
            var 交=球.求交(中心.add(球.偏移),从,到,半径);
            if (交.相交() && (!近.相交() || 交.参数t()<近.参数t())) 近=交;
        }
        return 近;
    }
}
