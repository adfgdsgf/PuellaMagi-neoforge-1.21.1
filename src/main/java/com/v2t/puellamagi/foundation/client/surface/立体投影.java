package com.v2t.puellamagi.foundation.client.surface;

import com.v2t.puellamagi.foundation.geometry.预览视角;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import static java.lang.Math.*;

/** 一个世界锚点与观察者各自的取景面。投影的 Z 保留距取景面的深度，供整笔反投影。 */
public final class 立体投影 implements 操作表面 {
    private final double 半径;
    private final Quaternionf 旋转=new Quaternionf();
    private 光幕 基座,取景;
    private double 眼距;

    public 立体投影(double 半径) {this.半径=半径;}
    @Override public 编辑空间 操作() {return new 立体操作(this);}
    public double 眼距() {return 眼距;}
    public double 半径() {return 半径;}
    @Override public boolean 附着() {return false;}
    public 光幕 基座() {return 基座;}
    public Vec3 观察点() {return 局部(取景.世界(new Vec3(0,0,眼距)));}
    public 光幕 取景() {return 取景;}

    public void 更新(光幕 基座,Vec3 眼,预览视角 角) {
        this.基座=基座;
        旋转.set(角.旋转());
        var 视向=基座.中心().subtract(眼);
        眼距=max(1e-5,视向.length()/基座.单位());
        var 前=视向.lengthSqr()<1e-9?基座.前():视向.normalize();
        var 右=基座.下().cross(前);
        if(右.lengthSqr()<1e-6) 右=前.cross(基座.右()).cross(前);
        右=右.normalize();
        取景=new 光幕(基座.中心(),右,前.cross(右),前,基座.单位());
    }

    public Vec3 世界(Vec3 局部) {return 基座.世界(new Vec3(旋转.transform(局部.toVector3f())));}
    public Vec3 局部(Vec3 世界) {return new Vec3(旋转.transformInverse(基座.局部(世界).toVector3f()));}

    @Override public double 透视(double 深) {return 眼距/max(.01,眼距-深);}
    @Override public Vec3 投影(Vec3 局部) {
        var p=取景.局部(世界(局部));
        double k=透视(p.z);
        return new Vec3(p.x*k,p.y*k,p.z);
    }
    @Override public boolean 可见(Vec3 投影) {return 投影.z<眼距;}
    public Vec3 反投影(Vec3 p) {
        double k=1/透视(p.z);
        return 局部(取景.世界(new Vec3(p.x*k,p.y*k,p.z)));
    }
    public Vec3 限位(Vec3 点) {
        return 点.lengthSqr()<=半径*半径?点:点.normalize().scale(半径);
    }
    @Override public Vec3 落点(Vec3 点,double 容差) {return 限位(反投影(点));}
    public Vec3 经过(Vec3 屏,double 深) {return new Vec3(屏.x,屏.y,深);}

    /** 直接与世界中的球相交，按最先碰到的表面比较遮挡。 */
    public static double 首交(光幕.光标射线 射线,Vec3 中心,double 半径) {
        var 差=中心.subtract(射线.眼());
        double 前距=差.dot(射线.向());
        double 余=半径*半径-差.lengthSqr()+前距*前距;
        if(前距<=0 || 余<=0) return Double.POSITIVE_INFINITY;
        double 距=max(0,前距-sqrt(余));
        return 距<=射线.限()?距:Double.POSITIVE_INFINITY;
    }

    public 光幕.命中 瞄准(光幕.光标射线 射线,double 深) {
        var 交=延伸(射线,深);
        return 交!=null && 交.距()<=射线.限()?交:null;
    }

    /** 取景面可延伸到画幅之外。遮挡限制可以落下的位置，不改变拖动中的深度。 */
    public 光幕.命中 延伸(光幕.光标射线 射线,double 深) {
        double 夹角=射线.向().dot(取景.前());
        if(夹角<1e-5 || 深>=眼距) return null;
        double 距=(眼距-深)*取景.单位()/夹角;
        var 屏=取景.局部(射线.沿线(眼距*取景.单位()/夹角));
        return new 光幕.命中(经过(屏,深),距);
    }
}
