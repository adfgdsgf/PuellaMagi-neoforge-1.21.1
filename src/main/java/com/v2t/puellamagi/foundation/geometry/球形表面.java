package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;

/** 体素格供原版枚举台阶和边界。逐轴裁剪沿用球体扫掠，和运动中的球共用同一个半径。 */
public final class 球形表面 extends ArrayVoxelShape {
    private static final int 分辨率=16;
    private static final BitSetDiscreteVoxelShape 单位球=构造();
    private final Vec3 中心;
    private final double 半径;

    public 球形表面(Vec3 中心,double 半径) {
        super(单位球,轴(中心.x,半径),轴(中心.y,半径),轴(中心.z,半径));
        this.中心=中心;
        this.半径=半径;
    }

    private static BitSetDiscreteVoxelShape 构造() {
        var 格=new BitSetDiscreteVoxelShape(分辨率,分辨率,分辨率);
        double r=分辨率*.5;
        for(int i=0;i<分辨率;i++) for(int j=0;j<分辨率;j++) for(int k=0;k<分辨率;k++) {
            double x=i+.5-r,y=j+.5-r,z=k+.5-r;
            if(x*x+y*y+z*z<=r*r) 格.fill(i,j,k);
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
        double 垂距平方=球体扫掠.离盒向量(中心,盒).with(轴,0).lengthSqr();
        if(垂距平方>=半径*半径) return 位移;
        var 终点=中心.with(轴,坐标-位移);
        double t=new 球体扫掠(中心,终点,半径).首次接触(盒);
        return 位移*Math.min(1,t);
    }
}
