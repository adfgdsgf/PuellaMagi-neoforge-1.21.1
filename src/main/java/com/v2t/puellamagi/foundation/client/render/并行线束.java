package com.v2t.puellamagi.foundation.client.render;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 只分开重合的线身。端点和每个接触点仍在原位，视线与线重合时平滑收束。 */
public record 并行线束(int 数量, double 间距, double 半径) {
    public double 偏移(int index) {
        if (数量 <= 1) return 0;
        double middle = (数量 - 1) * .5;
        return (index - middle) * Math.min(间距, 半径 / middle);
    }

    public List<Vec3> 分线(int index, Vec3 view, Vec3 start, List<Vec3> pivots, Vec3 end) {
        double offset = 偏移(index);
        if (offset == 0) return pivots;
        var path = new ArrayList<Vec3>();
        for (int i = 0; i <= pivots.size(); i++) {
            var next = i == pivots.size() ? end : pivots.get(i);
            var axis = next.subtract(start);
            double length = axis.length();
            if (length > 0) {
                var side = axis.scale(1 / length).cross(start.subtract(view));
                double spread = offset * Math.min(1, length / (8 * 半径));
                var delta = side.scale(spread / Math.max(半径, side.length()));
                // 二次弧的弦误差随分段数平方下降，短跨不必按长线细分。
                int steps = (int) Math.ceil(Math.sqrt(delta.length() / .002));
                for (int j = 1; j < steps; j++) {
                    double t = (double)j / steps;
                    path.add(start.lerp(next,t).add(delta.scale(4*t*(1-t))));
                }
            }
            if (i < pivots.size()) path.add(next);
            start = next;
        }
        return path;
    }
}
