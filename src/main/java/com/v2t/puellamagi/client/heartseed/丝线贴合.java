package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.client.render.出线轨迹;
import com.v2t.puellamagi.foundation.rope.横向接触;
import com.v2t.puellamagi.foundation.rope.垂度;
import com.v2t.puellamagi.system.heartseed.weave.丝线快照;
import com.v2t.puellamagi.system.heartseed.weave.材料帧;
import com.v2t.puellamagi.system.heartseed.weave.垂线快照;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** 接触独立结束。服务端已松开的物体只保留到客户端插值离开线面，不影响物理结算。 */
final class 丝线贴合 {
    private record 记录(横向接触 接触, int 时刻) {}
    private record 贴合(丝线快照 快照, Map<Integer, 记录> 缓存) {
        boolean 同一路径(丝线快照 state) {
            return 快照.根实体() == state.根实体() && 快照.线根().equals(state.线根()) && 快照.固定点().equals(state.固定点())
                    && 快照.目标实体()==state.目标实体() && 快照.支点().equals(state.支点())
                    && 快照.根挂点().equals(state.根挂点()) && 快照.头挂点().equals(state.头挂点());
        }
    }
    private static final int 插值上限 = 10;
    private static final WeakHashMap<Player, Map<Integer,贴合>> 上次 = new WeakHashMap<>();

    private static final WeakHashMap<Player,Map<Integer,垂度.跟踪>> 垂落 = new WeakHashMap<>();

    static 垂度.帧 垂度采样(Player p,int id,float partial,垂度.帧 frame,double span,double length) {
        var states=垂落.computeIfAbsent(p,key -> new HashMap<>());
        return states.computeIfAbsent(id,key -> new 垂度.跟踪())
                .采样((double)p.tickCount+partial,frame,span,length);
    }

    private record 过渡(材料帧 上帧,材料帧 本帧,double 起刻) {}
    private static final WeakHashMap<Player,Map<Integer,过渡>> 材料=new WeakHashMap<>();

    private static final WeakHashMap<Player,Map<垂线快照.标识,过渡>> 垂线=new WeakHashMap<>();

    static 材料帧 采样(Player p,int id,材料帧 frame,float partial) {
        return 采样(p,id,frame,partial,材料.computeIfAbsent(p,key -> new HashMap<>()));
    }

    static void 保留垂线(Player p,垂线快照 parts) {
        var map=垂线.get(p);
        if(map!=null) map.keySet().retainAll(parts.各段().stream().map(垂线快照.残段::来源).toList());
    }

    static 材料帧 采样(Player p,垂线快照.残段 segment,float partial) {
        return 采样(p,segment.来源(),segment.形状(),partial,垂线.computeIfAbsent(p,key -> new HashMap<>()));
    }

    private static <K> 材料帧 采样(Player p,K id,材料帧 frame,float partial,Map<K,过渡> map) {
        if(frame.点().isEmpty()) {
            map.remove(id);
            return frame;
        }
        double now=(double)p.tickCount+partial;
        var old=map.get(id);
        if(old==null || now<old.起刻) {
            map.put(id,new 过渡(frame,frame,now));
            return frame;
        }
        if(!old.本帧.equals(frame)) {
            old=new 过渡(old.本帧,frame,now);
            map.put(id,old);
        }
        return frame.插值(old.上帧,now-old.起刻);
    }

    private record 发射(float 起始, 出线轨迹 轨迹) {}
    private static final WeakHashMap<Player, Map<Integer,发射>> 出手 = new WeakHashMap<>();

    private 丝线贴合() {}
    static void 清除(Player p) { 上次.remove(p); 出手.remove(p); 垂落.remove(p); 材料.remove(p); 垂线.remove(p); }

    /** 同一条手持线只发射一次。重新收放、目标移动与方块转实体都沿用这个时钟。 */
    static 出线轨迹.帧 出线(Player p, int id, double span, float partial) {
        float now = p.tickCount + partial;
        var shot = 出手.computeIfAbsent(p,key -> new HashMap<>())
                .computeIfAbsent(id,key -> new 发射(now,出线轨迹.创建(span)));
        return shot.轨迹.采样(now - shot.起始);
    }

    private static AABB 碰撞箱(Player p, int id, float partial) {
        var e = p.level().getEntity(id);
        return e == null ? null : e.getBoundingBox().move(e.getPosition(partial).subtract(e.position()));
    }

    static void 保留(Player p, com.v2t.puellamagi.system.heartseed.weave.线组快照 group) {
        var shots = 出手.get(p);
        var map = 上次.get(p);
        var falls = 垂落.get(p);
        var materials=材料.get(p);
        if (shots == null && map == null && falls == null && materials==null) return;
        var active = new HashSet<Integer>();
        for (var entry : group.各线()) {
            active.add(entry.编号());
            if (shots != null && !entry.轨迹().手持()) shots.remove(entry.编号());
        }
        if (shots != null) shots.keySet().retainAll(active);
        if (map != null) map.keySet().retainAll(active);
        if (falls != null) falls.keySet().retainAll(active);
        if (materials!=null) materials.keySet().retainAll(active);
    }

    static List<Vec3> 支点(Player p, int id, 丝线快照 state, Vec3 root, Vec3 end, float partial,碰撞场景 world) {
        // 服务器的线端实体可能尚未进入本机追踪范围。
        if (end == null) return List.of();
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
        var path = state.重建(root,end,contacts,key -> 碰撞箱(p,key,partial),world);
        cache.values().removeIf(item -> item.时刻 < p.tickCount && path.受力里程(item.接触.实体()) < 0);
        return path.支点();
    }
}
