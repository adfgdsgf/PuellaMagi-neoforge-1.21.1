package com.v2t.puellamagi.foundation.physics;

/** 一格标准体积、一份相对质量。密度只表达同体积下的质量比。 */
public record 质量属性(double 体积, double 相对密度) {
    public static final 质量属性 标准方块 = new 质量属性(1,1);

    /** 有可靠物理几何的物体可直接提供，避免从姿态、渲染层或追踪盒重复估计。 */
    public interface 载体 { 质量属性 质量参数(); }

    public 质量属性 {
        if (!(体积>0 && 相对密度>0 && 体积*相对密度>0 && Double.isFinite(体积*相对密度)))
            throw new IllegalArgumentException("Invalid mass properties");
    }

    public static 质量属性 盒(double x,double y,double z) {
        return 标准方块.取体积(x*y*z);
    }

    public 质量属性 取体积(double volume) { return new 质量属性(volume,相对密度); }
    public double 质量() { return 体积*相对密度; }
    public double 逆质量() { return 1/质量(); }
}
