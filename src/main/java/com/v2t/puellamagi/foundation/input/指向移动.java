package com.v2t.puellamagi.foundation.input;

/** 与设备无关的单次角位移。单位为度和秒，纵向向下为正。 */
public record 指向移动(double 横移, double 纵移, double 秒) {
    /** 原版 Entity.turn 每单位对应的角度。 */
    public static final float 单位角度 = .15f;
    public boolean 有效() {
        return 秒 > 0 && Double.isFinite(秒) && Double.isFinite(横移) && Double.isFinite(纵移);
    }
    public boolean 有位移() { return 有效() && (横移 != 0 || 纵移 != 0); }
    public double 角速度() { return Math.hypot(横移, 纵移) / 秒; }
}
