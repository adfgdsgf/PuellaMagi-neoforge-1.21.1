package com.v2t.puellamagi.foundation.physics;

import com.v2t.puellamagi.foundation.geometry.球组;
import net.minecraft.world.phys.Vec3;
import java.util.function.IntToDoubleFunction;

/** 在未受力的材料坐标上平滑位移差。原有的棱角、曲率与粗细不参与平滑。 */
public final class 形变传递 {
    private 形变传递() {}

    public static Vec3[] 分担(球组 原形,Vec3 中心,Vec3[] 落点,IntToDoubleFunction 流动性,double 步长) {
        if(落点.length<=1 || 步长<=0) return 落点;
        var 样本=原形.各球();
        var 位移=new Vec3[落点.length];
        double 压缩=0;
        for(int i=0;i<落点.length;i++) {
            位移[i]=落点[i].subtract(中心.add(样本.get(i).偏移()));
            压缩=Math.max(压缩,位移[i].length());
        }
        if(压缩<=1e-6) return 落点;
        var 结果=new Vec3[落点.length];
        for(int i=0;i<落点.length;i++) {
            var 当前=样本.get(i);
            double 流动=流动性.applyAsDouble(i);
            // 接触越深，影响越向外扩展。邻域覆盖两侧的材料厚度，浓度高时传力更远。
            double 长=Math.sqrt(压缩*当前.半径())*(2-流动);
            double 权和=0,dx=0,dy=0,dz=0;
            for(int j=0;j<落点.length;j++) {
                var 邻=样本.get(j);
                double 跨度=当前.半径()+邻.半径()+长;
                double 距离平方=当前.偏移().distanceToSqr(邻.偏移());
                if(距离平方>=跨度*跨度) continue;
                double 比=1-距离平方/(跨度*跨度);
                double 权=比*比*原形.占比(j);
                dx+=权*位移[j].x;
                dy+=权*位移[j].y;
                dz+=权*位移[j].z;
                权和+=权;
            }
            if(权和==0) {结果[i]=落点[i];continue;}
            var 差=new Vec3(dx/权和,dy/权和,dz/权和).subtract(位移[i]);
            double 响应=-Math.expm1(-步长*(1+压缩/当前.半径())/流动);
            结果[i]=落点[i].add(差.scale(响应));
        }
        return 结果;
    }
}
