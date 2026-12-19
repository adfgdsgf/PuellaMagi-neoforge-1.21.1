package com.v2t.puellamagi.foundation.client.surface;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** 工具只看幕内坐标。承载物负责投影、遮挡和落点，空白处可以拒绝接收。 */
public interface 操作表面 {
    default 编辑空间 操作() {return new 平面操作(this);}
    Vec3 投影(Vec3 局部);
    @Nullable Vec3 落点(Vec3 幕内,double 容差);
    /** 贴附表面用可见网格约束每个落点，自由空间允许沿深度取点。 */
    default boolean 附着() {return true;}
    /** 笔圈在取景面上的真实尺度。选区与光圈共用这一份投影，不把观察深度当成横向距离。 */
    record 笔圈(Vec3 中心,double 半径) {
        public double 相对距离(Vec3 投影) {
            return Math.hypot(投影.x-中心.x,投影.y-中心.y)/半径;
        }
    }
    default double 透视(double 深) {return 1;}
    default 笔圈 取圈(Vec3 点,double 半径) {return new 笔圈(点,半径*透视(点.z));}
    default boolean 可见(Vec3 投影) {return true;}
    default boolean 可落笔(Vec3 点) {return 落点(点,1)!=null;}

    record 平面(double 横界,double 纵界) implements 操作表面 {
        @Override public boolean 附着() {return false;}
        @Override public Vec3 投影(Vec3 局部) {return 局部;}
        @Override public Vec3 落点(Vec3 点,double 容差) {
            return new Vec3(Math.clamp(点.x,-横界,横界),Math.clamp(点.y,-纵界,纵界),0);
        }
    }
}
