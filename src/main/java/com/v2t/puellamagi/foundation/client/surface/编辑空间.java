package com.v2t.puellamagi.foundation.client.surface;

import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.geometry.笔形;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import static java.lang.Math.*;

/** 工具只操作工作坐标。表面负责投影与反投影，操作方式决定笔触、位移和取样的维度。 */
public interface 编辑空间 {
    操作表面 表面();
    Vec3 笔尖(Vec3 指针);
    Vec3 工作点(Vec3 局部);
    Vec3 放置(Vec3 工作点);
    Vec3 刀面(Vec3 局部);
    笔形 笔形状();
    void 扫过(Vec3 从,Vec3 到,double 半径,double 间距,Consumer<Vec3> 接收);
    UnaryOperator<Vec3> 搬运(编辑空间 来源,Vec3 从,Vec3 至,Vec3 形心);

    default Vec3 聚散中心(Vec3 指针,Vec3 重心) {return 笔尖(指针);}
    default Vec3 移动(Vec3 原,Vec3 目标,double 跨距) {return 放置(目标);}
    default Vec3 可触投影(Vec3 局部,double 范围) {
        var 屏=表面().投影(局部);
        return 表面().可见(屏)?屏:null;
    }
    default 可见表层 表层(int 总数,java.util.function.IntFunction<Vec3> 取点,double 半径) {
        return 可见表层.无遮挡(总数);
    }
    default 握持 抓取(Vec3 指针) {return new 握持() {};}

    /** 同一次抓取持有自己的深度，外部不用维护模式开关。 */
    interface 握持 {
        default boolean 锁定选区() {return false;}
        default Double 深度() {return null;}
        default Vec3 平移(Vec3 指针) {return null;}
        default boolean 推拉(double 刻度) {return false;}
    }

    static double 线距平方(Vec3 点,Vec3 起,Vec3 止) {
        var 差=止.subtract(起);
        double t=clamp(点.subtract(起).dot(差)/max(1e-12,差.lengthSqr()),0,1);
        return 点.distanceToSqr(起.lerp(止,t));
    }
}
