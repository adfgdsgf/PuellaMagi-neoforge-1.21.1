package com.v2t.puellamagi.foundation.magic;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 合向和各个方向共享同一次采样。只在需要分辨来源时收集明细，界面数量限制不参与求和。 */
public final class 波动采样 {
    public record 感应(int 波纹, Vec3 来向) {}
    private final Vec3 中心;
    private final double 半径;
    private final boolean 分辨;
    private final ArrayList<感应> 明细 = new ArrayList<>();
    private int 数量;
    private Vec3 合向 = Vec3.ZERO;
    private double 最近 = Double.POSITIVE_INFINITY;

    public 波动采样(Vec3 中心, double 半径, boolean 分辨) {
        this.中心 = 中心;
        this.半径 = 半径;
        this.分辨 = 分辨;
    }

    public void 接收(魔力波动 波) {
        接收(波, 1);
    }

    public void 接收(魔力波动 波, double 透过率) {
        var 向量 = 波.接收(中心, 半径, 透过率);
        if (向量.lengthSqr() == 0) return;
        合向 = 合向.add(向量);
        数量++;
        最近 = Math.min(最近, 中心.distanceTo(波.位置()));
        if (分辨) 明细.add(new 感应(波.波纹(), 向量));
    }

    public Vec3 合向() { return 合向; }
    public double 最近() { return 最近; }
    public int 数量() { return 数量; }

    public List<感应> 最强(int 限额) {
        return 明细.stream().sorted(Comparator.comparingDouble((感应 点) -> 点.来向.lengthSqr()).reversed())
                .limit(限额).toList();
    }
}
