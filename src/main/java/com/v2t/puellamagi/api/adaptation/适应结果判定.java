package com.v2t.puellamagi.api.adaptation;

/** 最终结果判定的统一返回值。 */
public record 适应结果判定(boolean 是否有效, boolean 是否完全无效) {
    public static 适应结果判定 有效() { return new 适应结果判定(true, false); }
    public static 适应结果判定 无效() { return new 适应结果判定(false, true); }
}
