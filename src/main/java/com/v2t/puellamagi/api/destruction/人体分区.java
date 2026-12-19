package com.v2t.puellamagi.api.destruction;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 服务端身体坐标。站立尺寸与残缺机能使用同一组关节，卧姿没有可靠分区。 */
public record 人体分区(double 宽, double 高, double 眼高) {
    public enum 区域 { 头, 躯干, 手臂, 腿 }
    public double 腰高() { return 高 / 2; }
    public double 肩高() { return 2 * 眼高 - 高; }
    public double 臂距() { return 宽 / 2; }
    public double 腿距() { return 臂距() / 2; }

    public 区域 定位(double 横向, double 离地) {
        if (离地 >= 肩高()) return 区域.头;
        if (离地 < 腰高()) return 区域.腿;
        return Math.abs(横向) > 腿距() ? 区域.手臂 : 区域.躯干;
    }

    public static Optional<区域> 定位(Player 人, Vec3 世界点) {
        var 体 = new 人体分区(人.getBbWidth(), 人.getBbHeight(), 人.getEyeHeight());
        if (体.肩高() <= 体.腰高() || 人.isFallFlying() || 人.isSleeping()) return Optional.empty();
        var 本地 = 世界点.subtract(人.position()).yRot((float)Math.toRadians(人.yBodyRot));
        return Optional.of(体.定位(本地.x, 本地.y));
    }
}
