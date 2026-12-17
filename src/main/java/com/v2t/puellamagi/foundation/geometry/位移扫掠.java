package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntConsumer;

/** 补查一刻内已经移出局部搜索框的物体。只收碰撞裁剪后的真实行程，直接改坐标不产生轨迹。 */
public final class 位移扫掠 {
    private record 经过(Vec3 起点, Vec3 终点, AABB 范围) {
        boolean 结束于(Vec3 point) { return 终点.distanceToSqr(point) < 1e-12; }
    }

    private final Map<Integer,经过> 各段 = new HashMap<>();
    private long 时刻;

    public void 登记(long tick, int id, Vec3 start, AABB box, Vec3 movement) {
        if (tick != 时刻) {
            各段.clear();
            时刻 = tick;
        }
        var last = 各段.get(id);
        var bounds = box.expandTowards(movement);
        var end = start.add(movement);
        var path = last != null && last.结束于(start)
                ? new 经过(last.起点,end,last.范围.minmax(bounds)) : new 经过(start,end,bounds);
        各段.put(id,path);
    }

    public void 查询(long tick, AABB bounds, IntConsumer candidate) {
        if (tick != 时刻) return;
        各段.forEach((id,path) -> {
            if (path.范围.intersects(bounds)) candidate.accept(id);
        });
    }

    public Vec3 位移(long tick,int id,Vec3 position) {
        var path = tick == 时刻 ? 各段.get(id) : null;
        return path != null && path.结束于(position) ? path.终点.subtract(path.起点) : Vec3.ZERO;
    }
}
