package com.v2t.puellamagi.foundation.client.surface;

import com.v2t.puellamagi.foundation.geometry.幕位;
import com.v2t.puellamagi.foundation.geometry.球形摆放;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import static java.lang.Math.*;

/** 共用世界平面。幕内 X 向右，Y 向下，Z 向观众。命中、绘制和跨幕移动使用同一变换。 */
public record 光幕(Vec3 中心,Vec3 右,Vec3 下,Vec3 前,double 单位) {
    public record 环境(Vec3 原点,Vec3 右,Vec3 下,Vec3 前,球形摆放 场地) {
        public 光幕 展开(幕位 位,double 半径,double 进度) {
            Vec3 目标=位.位置(原点,右,下,前);
            double 单位=位.倍率()*.0084;
            var 位置=场地.靠近(原点,目标,半径*单位).orElse(目标);
            Vec3 方向=位置.subtract(原点).normalize();
            if(方向.lengthSqr()<.01) 方向=前;
            Vec3 横=下.cross(方向).normalize();
            if(横.lengthSqr()<.01) 横=右;
            return new 光幕(位置.add(下.scale((1-进度)*.28)),横,方向.cross(横),方向,单位*max(.001,进度));
        }
    }
    public record 光标射线(Vec3 眼,Vec3 向,double 限) {
        public Vec3 沿线(double 距) { return 眼.add(向.scale(距)); }
    }
    public record 命中(Vec3 点,double 距) {
        public boolean 位于(double x,double y,double 横半宽,double 纵半高) {
            return abs(点.x-x)<=横半宽 && abs(点.y-y)<=纵半高;
        }
    }

    /** 绕横轴放平。明确的世界向上方向让同一桌面不随观察者的视角倾斜。 */
    public 光幕 平放(double 进度,double 下移) {
        if(进度<=0) return this;
        double t=min(1,进度);
        var 竖=new Vec3(0,-1,0);
        var 水平=new Vec3(前.x,0,前.z);
        水平=水平.lengthSqr()>1e-8?水平.normalize():右.cross(竖).normalize();
        var 横=竖.cross(水平).normalize();
        double 仰=asin(clamp(前.dot(竖),-1,1));
        double 角=仰+(PI/2-仰)*t;
        var 向=水平.scale(cos(角)).add(竖.scale(sin(角)));
        return new 光幕(中心.add(竖.scale(下移*单位*t)),横,向.cross(横),向,单位);
    }

    public 光幕 缩放(double 比例) {
        return new 光幕(中心,右,下,前,单位*比例);
    }

    public Vec3 世界(Vec3 点) { return 中心.add(右.scale(点.x*单位)).add(下.scale(点.y*单位)).subtract(前.scale(点.z*单位)); }
    public Vec3 局部(Vec3 点) {
        var v=点.subtract(中心);
        return new Vec3(v.dot(右),v.dot(下),-v.dot(前)).scale(1/单位);
    }

    public 命中 相交(光标射线 射线) {
        double 正=射线.向.dot(前);
        if (正<=1e-5) return null;
        double 深=中心.subtract(射线.眼).dot(前)/正;
        if (深<=.1 || 深>射线.限) return null;
        return new 命中(局部(射线.沿线(深)),深);
    }

    public Matrix4f 矩阵(Matrix4f 观察,Vec3 眼) {
        var 变换=new Matrix4f();
        for (int i=0;i<3;i++) {
            var v=(i==0?右:i==1?下:前.reverse()).scale(单位);
            变换.setColumn(i,new Vector4f((float)v.x,(float)v.y,(float)v.z,0));
        }
        var 位=中心.subtract(眼);
        变换.setTranslation((float)位.x,(float)位.y,(float)位.z);
        return 变换.mulLocal(观察);
    }
}
