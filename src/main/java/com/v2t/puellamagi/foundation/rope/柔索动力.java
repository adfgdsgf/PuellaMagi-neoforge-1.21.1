package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.physics.地面支撑;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;

/** 固定端由每次输入决定的材料链。节点随材料移动，只有收放才改变它们代表的里程。 */
final class 柔索动力 {
    static final int 子步=3;
    private static final int 迭代=6;
    private static final double 步长=1.0/子步;
    private final int 末;
    private final Vec3[] 点, 前, 弯矩;
    private final double[] 拉力,右权,增量;
    private final Vec3[] 轴;
    private final double 长度;
    private int 首动,尾动;
    private final 索段自接触 自接触;

    private 柔索动力(double length) {
        this(length,new Vec3[节点数(length)],new Vec3[节点数(length)]);
    }

    private static int 节点数(double length) { return 1+Math.max(2,(int)Math.ceil(length/线形.采样间距)); }

    柔索动力(double length,Vec3[] points,Vec3[] previous) {
        长度=length;
        点=points;
        前=previous;
        自接触=new 索段自接触(前,点);
        末=点.length-1;
        弯矩=new Vec3[末+1];
        拉力=new double[末+1];
        右权=new double[末+1];
        增量=new double[末+1];
        轴=new Vec3[末+1];
    }

    柔索动力(List<Vec3> path,double length) {
        this(length);
        if(path.size()==末+1) {
            path.toArray(点);
            System.arraycopy(点,0,前,0,点.length);
            return;
        }
        var curve=new 弧长路径(path);
        for(int i=0;i<=末;i++) 点[i]=前[i]=curve.位置(curve.长度()*i/末);
    }

    List<Vec3> 位置() { return List.of(点); }

    /** 以末端为材料里程原点。只在首端进出材料，新点继承原位置与速度。 */
    柔索动力 收放(double length) {
        if(length==长度) return this;
        var next=new 柔索动力(length);
        for(int i=0;i<=next.末;i++) {
            double u=Math.clamp(末*(1-(next.末-i)*length/next.末/长度),0,末);
            int j=Math.min((int)u,末-1);
            next.点[i]=点[j].lerp(点[j+1],u-j);
            next.前[i]=前[j].lerp(前[j+1],u-j);
        }
        next.点[0]=next.前[0]=点[0];
        return next;
    }

    boolean 推进(Vec3 a,Vec3 b,绳材 material,碰撞场景 world) {
        return 推进(a,b,material,world,material.半径());
    }

    /** 无材料的旧断线只保留长度约束。新断线仅改变端点条件。 */
    boolean 推进(Vec3 a,Vec3 b,绳材 material,碰撞场景 world,double radius) {
        首动=a==null ? 0 : 1;
        尾动=b==null ? 末 : 末-1;
        double ds=长度/末;
        if(ds<=1e-9) return true;
        double mass=material==null ? 0 : material.线密度()*ds;
        double stretch=material==null ? 0 : mass/(material.刚度(ds)*步长*步长);
        double bend=material==null ? 0 : mass*ds*ds*ds/(material.抗弯刚度()*步长*步长);
        // 将既有的轻载恢复系数用作每刻保留的振动速度比，分摊到子步。
        double keep=Math.pow(material==null ? .96 : material.碰撞().轻载恢复系数(),步长);
        var contact=new 滑移碰撞(world,radius);
        var root=点[0];
        var tip=点[末];
        for(int step=1;step<=子步;step++) {
            if(a!=null) {
                前[0]=点[0];
                点[0]=step==子步?a:root.lerp(a,step*步长);
            }
            if(b!=null) {
                前[末]=点[末];
                点[末]=step==子步?b:tip.lerp(b,step*步长);
            }
            for(int i=首动;i<=尾动;i++) {
                var p=点[i];
                点[i]=索段运动.预测(p,前[i],keep,步长);
                前[i]=p;
            }
            Arrays.fill(拉力,0);
            Arrays.fill(弯矩,Vec3.ZERO);
            for(int pass=0;pass<迭代;pass++) {
                boolean reverse=(pass&1)!=0;
                if(material!=null) for(int i=1;i<末;i++) 抗弯(reverse ? 末-i : i,bend);
                轴向(ds,stretch);
            }
            for(int i=首动;i<=尾动;i++) {
                var p=contact.滑动(前[i],点[i]);
                double normal=p.y-点[i].y;
                if(normal>0 && material!=null) {
                    if(i>0 && i<末) p=受压偏移(i,p,ds,material.半径());
                    double slip=world.滑度(p.add(0,-material.半径()-1e-4,0));
                    var motion=地面支撑.接地(p.subtract(前[i]),normal,slip,material.绕线摩擦());
                    p=contact.滑动(前[i],前[i].add(motion));
                }
                点[i]=p;
            }
            if(material!=null) 自接触.求解(首动,尾动,ds,radius,material.绕线摩擦(),contact);
            // 几何去穿透与从挂点补齐短段只校正位置，不把校正量当成下一步的惯性。
            for(int i=首动;i<=尾动;i++) 弯矩[i]=点[i];
            索段运动.避障(点,contact,首动,尾动,null);
            for(int i=首动;i<=尾动;i++) {
                if(b==null && i>0) 点[i]=contact.接续(点[i-1],点[i],ds);
                前[i]=前[i].add(点[i].subtract(弯矩[i]));
            }
        }
        return contact.已触地();
    }

    /** 贴地节点两侧同时受压时，微小的横向屈曲沿原弯曲侧发展。对称直线的初始偏移受线径限制。 */
    private Vec3 受压偏移(int i,Vec3 p,double ds,double radius) {
        double compression=ds-Math.max(p.distanceTo(点[i+1]),p.distanceTo(点[i-1]));
        if(compression<=0) return p;
        var edge=前[i+1].subtract(前[i-1]);
        var side=new Vec3(-edge.z,0,edge.x).normalize();
        double d=p.subtract(前[i+1].lerp(前[i-1],.5)).dot(side);
        return p.add(side.scale(Math.copySign(Math.min(radius,compression),d)));
    }

    /** 共享节点使相邻两段的轴向约束耦合。线性化后是三对角系统，正消反代一次处理整条链。 */
    private void 轴向(double ds,double alpha) {
        for(int i=1;i<=末;i++) {
            var edge=点[i].subtract(点[i-1]);
            double len=edge.length();
            轴[i]=len>1e-9?edge.scale(1/len):前[i].subtract(前[i-1]).normalize();
            增量[i]=ds-len-alpha*拉力[i];
        }
        for(int i=1;i<=末;i++) {
            double a=i>1?轴[i-1].dot(轴[i]):0;
            double b=i<末?轴[i+1].dot(轴[i]):0;
            int weight=(i>首动?1:0)+(i<=尾动?1:0);
            double inv=1/(weight+alpha-a*右权[i-1]);
            右权[i]=b*inv;
            增量[i]=(增量[i]+a*增量[i-1])*inv;
        }
        for(int i=末;i>=1;i--) {
            if(i<末) 增量[i]+=右权[i]*增量[i+1];
            拉力[i]+=增量[i];
        }
        for(int i=首动;i<=尾动;i++) {
            if(i>0) 点[i]=点[i].add(轴[i].scale(增量[i]));
            if(i<末) 点[i]=点[i].subtract(轴[i+1].scale(增量[i+1]));
        }
    }

    /** 二阶差分近似曲率。急弯时按半角余弦降低柔度，避免折回时抗弯力消失。 */
    private void 抗弯(int i,double alpha) {
        int weight=4+(i>首动?1:0)+(i<尾动?1:0);
        var curvature=点[i-1].subtract(点[i]).add(点[i+1].subtract(点[i]));
        var u=点[i].subtract(点[i-1]).normalize();
        var v=点[i+1].subtract(点[i]).normalize();
        double cos2=Math.max(0,(1+u.dot(v))*.5);
        alpha*=cos2*cos2;
        var dl=curvature.add(弯矩[i].scale(alpha)).scale(-1/(weight+alpha));
        弯矩[i]=弯矩[i].add(dl);
        if(i>首动) 点[i-1]=点[i-1].add(dl);
        点[i]=点[i].subtract(dl.scale(2));
        if(i<尾动) 点[i+1]=点[i+1].add(dl);
    }
}
