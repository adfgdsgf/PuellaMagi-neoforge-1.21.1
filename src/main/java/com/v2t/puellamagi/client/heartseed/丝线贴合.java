package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.foundation.rope.横向接触;
import com.v2t.puellamagi.system.heartseed.weave.丝线快照;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** 接触独立结束。服务端已松开的物体只保留到客户端插值离开线面，不影响物理结算。 */
final class 丝线贴合 {
    private record 记录(横向接触 接触, int 时刻) {}
    private record 贴合(丝线快照 快照, Map<Integer, 记录> 缓存) {
        boolean 同一路径(丝线快照 state) {
            return 快照.线根().equals(state.线根()) && 快照.固定点().equals(state.固定点()) && 快照.支点().equals(state.支点());
        }
    }
    static final int 插值上限 = 10;
    private static final WeakHashMap<Player, Map<Integer,贴合>> 上次 = new WeakHashMap<>();

    private 丝线贴合() {}
    static void 清除(Player p) { 上次.remove(p); }

    private static AABB 碰撞箱(Player p, int id, float partial) {
        var e = p.level().getEntity(id);
        return e == null ? null : e.getBoundingBox().move(e.getPosition(partial).subtract(e.position()));
    }

    static 受载路径 末帧(Player p, 丝线快照 state, Vec3 root, Vec3 end, float partial) {
        return 重建(p, state, root, end, partial, state.接触());
    }

    private static 受载路径 重建(Player p, 丝线快照 state, Vec3 root, Vec3 end, float partial, List<横向接触> contacts) {
        return 受载路径.求解(root, end, state.支点(), contacts, id -> 碰撞箱(p, id, partial), new 方块碰撞(p))
                .orElseGet(() -> new 受载路径(state.支点(), List.of(), List.of()));
    }

    static void 保留(Player p, com.v2t.puellamagi.system.heartseed.weave.线组快照 group) {
        var map = 上次.get(p);
        if (map != null) map.keySet().removeIf(id -> group.各线().stream().noneMatch(e -> e.编号() == id));
    }

    static List<Vec3> 支点(Player p, int id, 丝线快照 state, Vec3 root, Vec3 end, float partial) {
        var map = 上次.computeIfAbsent(p,key -> new HashMap<>());
        var old = map.get(id);
        if (old != null && !old.同一路径(state)) {
            map.remove(id);
            old = null;
        }
        if (old == null && state.接触().isEmpty()) return state.支点();
        var cache = old == null ? new HashMap<Integer, 记录>() : old.缓存;
        for (var c : state.接触()) cache.put(c.实体(), new 记录(c, p.tickCount));
        cache.values().removeIf(item -> {
            if (item.时刻 == p.tickCount) return false;
            if (p.tickCount - item.时刻 > 插值上限) return true;
            var box = 碰撞箱(p, item.接触.实体(), partial);
            return box == null || item.接触.解析(root, end, state.支点(), box).isEmpty();
        });
        if (cache.isEmpty()) {
            map.remove(id);
            return state.支点();
        }
        if (old == null) map.put(id, new 贴合(state, cache));
        var contacts = cache.values().stream().map(记录::接触).toList();
        var path = 重建(p, state, root, end, partial, contacts);
        cache.values().removeIf(item -> item.时刻 < p.tickCount && path.受力里程(item.接触.实体()) < 0);
        return path.支点();
    }
}
