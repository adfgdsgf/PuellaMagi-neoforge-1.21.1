package com.v2t.puellamagi.foundation.energy;

/** 一个结算周期内已经买下的额度。降档不退款，重新升档也不重复收费。 */
public record 预付额度(float 已付) {
    public static final 预付额度 空 = new 预付额度(0);

    public 预付额度 {
        if (!Float.isFinite(已付) || 已付 < 0) throw new IllegalArgumentException("无效的预付额度");
    }

    public float 差额(float 需要) { return Math.max(0, 需要 - 已付); }

    /** 只在扣款和资源预留都成功后调用。 */
    public 预付额度 补足(float 需要) {
        return 需要 > 已付 ? new 预付额度(需要) : this;
    }
}
