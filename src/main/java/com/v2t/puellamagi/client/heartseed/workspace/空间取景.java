package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.魔力试样;
import net.minecraft.world.phys.Vec3;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力试样.*;
import static java.lang.Math.*;

/** 以观察者为原点的透视坐标。反投影后交给世界深度测试，墙和地面会遮挡试样。 */
record 空间取景(Vec3 眼, Vec3 右, Vec3 下, Vec3 前) {
    static final double 焦距=540;

    record 点(double x,double y,double z) {}

    点 投影(Vec3 世界) {
        Vec3 差=世界.subtract(眼);
        double d=差.dot(前);
        double 比=焦距/max(.05,d);
        return new 点(差.dot(右)*比,差.dot(下)*比,-d/单位);
    }

    Vec3 还原(点 位置) {
        double d=-位置.z*单位;
        return 眼.add(前.scale(d)).add(右.scale(位置.x*d/焦距)).add(下.scale(位置.y*d/焦距));
    }

    /** 局部轴随引出时的视线固定。换人观察只换取景，样品朝向不变。 */
    record 姿态(空间取景 视点,Vec3 中心,Vec3 横,Vec3 纵,Vec3 向外,double 尺度,double 透视) {
        姿态(空间取景 视,魔力试样 样,Vec3 位置,double 比例) {
            this(视,位置,样.右(),样.下(),样.朝向().reverse(),比例,
                    焦距*单位/max(.45,位置.subtract(视.眼).dot(视.前)));
        }
        static 姿态 朝内(空间取景 视,魔力试样 样,Vec3 位置,double 尺度,double 展开) {
            var 差=位置.subtract(样.环心());
            var 朝外=样.朝向().lerp(差.normalize(),展开);
            var 横=样.下().cross(朝外);
            if (横.lengthSqr()<1e-6) return new 姿态(视,样,位置,尺度);
            横=横.normalize();
            var 向内=朝外.normalize().reverse();
            return new 姿态(视,位置,横,横.cross(向内),向内,尺度,焦距*单位/max(.45,位置.subtract(视.眼()).dot(视.前())));
        }
        点 投影(Vec3 局部) {
            double k=单位*尺度;
            return 视点.投影(中心.add(横.scale(k*局部.x)).add(纵.scale(k*局部.y)).add(向外.scale(k*局部.z)));
        }
    }
}
