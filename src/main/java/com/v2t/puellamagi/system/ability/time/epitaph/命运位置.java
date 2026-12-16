package com.v2t.puellamagi.system.ability.time.epitaph;

/**
 * 命运位置 — 时删期间使用者的"命运帧位置"
 *
 * 时删期间，使用者本人已脱离锁定自由行动，但在其他观察者眼里
 * 应该看到他"按命运继续行动"（即录制中该帧的位置）。
 * 本类就是这个命运帧位置的不可变数据载体。
 *
 * 使用场景：
 * - 每tick由 复刻引擎.驱动实体帧() 写入 命运位置缓存
 * - sendChanges 位置欺骗时由 EpitaphReplayServerEntityMixin 读取
 *
 * 说明：原为 复刻引擎 的内部静态类，批次2分层重构时抽离为同包独立类，
 * 让"位置欺骗数据"自成一体，复刻引擎不再承载它。
 */
public final class 命运位置 {

    public final double x, y, z;
    public final float yRot, xRot;
    public final float yBodyRot, yHeadRot;

    public 命运位置(double x, double y, double z,
                   float yRot, float xRot,
                   float yBodyRot, float yHeadRot) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yRot = yRot;
        this.xRot = xRot;
        this.yBodyRot = yBodyRot;
        this.yHeadRot = yHeadRot;
    }
}
