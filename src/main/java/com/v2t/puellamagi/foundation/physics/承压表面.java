package com.v2t.puellamagi.foundation.physics;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** 沿承重轴压缩，底面不动。自由空间内按体积守恒向两侧铺开，遇到障碍时限制展宽。 */
public final class 承压表面 {
    private record 支点(int 序,横向让位 空间,AABB 足底,double 最薄) {
        double 顶(double 竖径) {
            var 形=空间.求(竖径);
            double 距=球体扫掠.离盒向量(形.中心(),足底).horizontalDistanceSqr();
            return 形.中心().y+竖径*Math.sqrt(Math.max(0,1-距/(形.半宽()*形.半宽())));
        }
    }
    public record 接触区(double 高度,double 行程,double 正向占比,List<支点> 支点集) {}

    private final double[] 缩径;
    private boolean 受压;

    private final Vec3[] 偏向;
    private final double 核心比例;
    public 承压表面(球组 原形,double 核心比例) {
        if(!(核心比例>0 && 核心比例<=1)) throw new IllegalArgumentException("压缩比例越界");
        this.核心比例=核心比例;
        缩径=new double[原形.各球().size()];
        偏向=new Vec3[缩径.length];
    }

    /** 取接触域的最高支点。边缘擦过时，只有法向分量能承载，离散球重叠不重复计力。 */
    public static 接触区 测量(球组 原形,球组 当前,Vec3 中心,AABB 物体,double 高度,double 核心比例,碰撞场景 场景) {
        var 足底=物体.move(中心.reverse());
        double 底限=Double.NEGATIVE_INFINITY,正向=0;
        var 支点集=new ArrayList<支点>();
        for(int i=0;i<当前.各球().size();i++) {
            var 球=当前.各球().get(i);
            var 点=球.偏移();
            if(点.y>=足底.minY) continue;
            double 横距=球体扫掠.离盒向量(点,足底).horizontalDistanceSqr();
            double 余=1-横距/(球.横径()*球.横径());
            if(余<=0) continue;
            double 底=中心.y+点.y-球.半径();
            var 原=原形.各球().get(i);
            double 核=原.半径()*核心比例;
            if(底+2*原.半径()<底限) continue;
            var 承压点=中心.add(原.偏移());
            var 向=承压点.subtract(物体.getCenter()).multiply(1,0,1);
            double 尺度=原.半径()+.5*Math.max(物体.getXsize(),物体.getZsize());
            var 空间=横向让位.测量(场景,承压点,原.半径(),核,向.scale(1/尺度));
            var 支=new 支点(i,空间,物体,核);
            底限=Math.max(底限,支.顶(核));
            double 顶=中心.y+点.y+球.半径()*Math.sqrt(余);
            if(顶>=高度-1e-6) 正向=Math.max(正向,余);
            支点集.add(支);
        }
        double 余=Double.isFinite(底限)?Math.max(0,高度-底限):0;
        return new 接触区(高度,余,正向,List.copyOf(支点集));
    }

    /** 求足底恰好接触时的竖径。偏心时接触高度也受铺开后的横径影响。 */
    public void 压入(球组 原形,接触区 区,double 行程) {
        double 高=区.高度()-Math.min(行程,区.行程());
        for(var 支:区.支点集()) {
            int i=支.序();
            double 原径=原形.各球().get(i).半径();
            double 上=原径-缩径[i],下=支.最薄();
            if(支.顶(上)<=高) continue;
            while(上-下>1e-8) {
                double 中=(下+上)*.5;
                if(支.顶(中)>高) 上=中;
                else 下=中;
            }
            缩径[i]=原径-下;
            偏向[i]=支.空间().偏向();
        }
        受压=true;
    }

    public 球组 轮廓(球组 原形,Vec3 中心,碰撞场景 场景) {
        var 偏移=new Vec3[缩径.length];
        var 半径=new double[缩径.length];
        var 横径=new double[缩径.length];
        for(int i=0;i<缩径.length;i++) {
            var 球=原形.各球().get(i);
            double 径=球.半径(),核=径*核心比例;
            double 压=Math.min(缩径[i],径-核);
            半径[i]=径-压;
            偏移[i]=球.偏移();
            横径[i]=径;
            if(压>0) {
                var 形=横向让位.测量(场景,中心.add(球.偏移()),径,核,偏向[i]).求(半径[i]);
                偏移[i]=形.中心().subtract(中心);
                横径[i]=形.半宽();
            }
        }
        return 原形.变形(偏移,半径,横径);
    }

    /** 受压当步不回顶。返回 false 后调用方释放状态，静置表面无需持续计算。 */
    public boolean 回复(double 比例,double 精度) {
        if(受压) {受压=false;return true;}
        boolean 剩余=false;
        for(int i=0;i<缩径.length;i++) {
            缩径[i]*=1-比例;
            // 最后几步合并到还能实际抬动物体的一步，避免表面先越过脚底。
            if(2*缩径[i]*比例<=精度) 缩径[i]=0;
            else 剩余=true;
        }
        return 剩余;
    }
}
