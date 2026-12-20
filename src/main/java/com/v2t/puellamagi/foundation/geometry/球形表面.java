package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import it.unimi.dsi.fastutil.doubles.DoubleLists;

/** 体素格只供原版查询占用范围。台阶候选和逐轴裁剪使用实际球面。 */
public final class 球形表面 extends ArrayVoxelShape {
    private static final int 分辨率=16;
    private static final BitSetDiscreteVoxelShape 单位球=构造();
    private final Vec3 中心;
    private final double 半径,横径;
    private final DoubleList 台阶;

    public 球形表面(Vec3 中心,double 半径) {
        this(中心,半径,半径);
    }

    public 球形表面(Vec3 中心,double 半径,double 横径) {
        super(单位球,轴(中心.x,横径),轴(中心.y,半径),轴(中心.z,横径));
        this.横径=横径;
        this.中心=中心;
        this.半径=半径;
        台阶=DoubleLists.singleton(中心.y+半径);
    }

    public DoubleList 台阶高度() {return 台阶;}

    private static BitSetDiscreteVoxelShape 构造() {
        var 格=new BitSetDiscreteVoxelShape(分辨率,分辨率,分辨率);
        double r=分辨率*.5;
        for(int i=0;i<分辨率;i++) for(int j=0;j<分辨率;j++) for(int k=0;k<分辨率;k++) {
            // 实际碰撞先精确筛选。供原版复核的体素覆盖所有相交小格，不能漏掉球冠边缘。
            double x=Math.max(0,Math.abs(i+.5-r)-.5);
            double y=Math.max(0,Math.abs(j+.5-r)-.5);
            double z=Math.max(0,Math.abs(k+.5-r)-.5);
            if(x*x+y*y+z*z<r*r) 格.fill(i,j,k);
        }
        return 格;
    }

    private static double[] 轴(double 中,double 径) {
        double[] 轴=new double[分辨率+1];
        for(int i=0;i<=分辨率;i++) 轴[i]=中+径*(2.*i/分辨率-1);
        return 轴;
    }

    public static boolean 相交(Vec3 中心,double 半径,AABB 盒) {
        return 盒.distanceToSqr(中心)<半径*半径;
    }

    @Override public double collide(Direction.Axis 轴,AABB 盒,double 位移) {
        // 移动物体相对球的位移，等价于球相对物体的反向位移。允许离开已接触的面。
        double 坐标=中心.get(轴);
        if(位移==0 || (位移>0 ? 坐标<=盒.max(轴) : 坐标>=盒.min(轴))) return 位移;
        // 垂直于运动轴的投影必须有重叠。刚好擦过球冠时，切点没有反向的法向分量。
        var 垂距=球体扫掠.离盒向量(中心,盒).with(轴,0);
        double 余=1-垂距.horizontalDistanceSqr()/(横径*横径)-垂距.y*垂距.y/(半径*半径);
        if(余<=2*Shapes.EPSILON/Math.min(横径,半径)) return 位移;
        double 跨距=(轴==Direction.Axis.Y?半径:横径)*Math.sqrt(余);
        double 净距=(位移>0?坐标-盒.max(轴):盒.min(轴)-坐标)-跨距;
        // 接触面复原时可能先于下一次位移抵达脚底。已接触时禁止继续深入，仍允许离面。
        return Math.copySign(Math.min(Math.abs(位移),Math.max(0,净距)),位移);
    }
}
