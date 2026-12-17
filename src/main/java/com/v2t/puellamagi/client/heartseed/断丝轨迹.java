package com.v2t.puellamagi.client.heartseed;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 断点向两端退回时仍沿原折线经过支点。没有横向撞击时，沿弧长在中点断开。 */
record 断丝轨迹(List<Vec3> 路径, double 总长, double 断点) {
    static 断丝轨迹 切开(Vec3 root, Vec3 end, List<Vec3> bends, int hit) {
        var points = new ArrayList<Vec3>();
        points.add(root);
        points.addAll(bends);
        points.add(end);
        double total = 0, cut = 0;
        for (int i = 0; i + 1 < points.size(); i++) {
            double length = points.get(i).distanceTo(points.get(i + 1));
            if (i == hit) cut = total + length * .5;
            total += length;
        }
        return new 断丝轨迹(List.copyOf(points), total, hit < 0 ? total * .5 : cut);
    }

    List<Vec3> 片段(boolean back, double remaining) {
        var path = back ? 路径.reversed() : 路径;
        double left = (back ? 总长 - 断点 : 断点) * remaining;
        var result = new ArrayList<Vec3>();
        result.add(path.getFirst());
        for (int i = 1; i < path.size() && left > 0; i++) {
            var a = path.get(i - 1);
            var b = path.get(i);
            double length = a.distanceTo(b);
            if (length <= 1e-8) continue;
            result.add(left < length ? a.lerp(b, left / length) : b);
            left -= length;
        }
        return result;
    }
}
