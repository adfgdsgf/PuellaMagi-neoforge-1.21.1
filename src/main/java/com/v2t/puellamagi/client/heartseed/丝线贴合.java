package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.weave.丝线快照;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.WeakHashMap;

/** 服务端的脱离通知可能早于原版实体插值结束。只延续画面中仍存在的接触，不影响物理结算。 */
final class 丝线贴合 {
    private record 贴合(丝线快照 快照, int 时刻) {}

    // 原版生物插值通常需要三刻，船最长需要十刻。丢失位置包时也必须收回。
    static final int 插值上限 = 10;
    private static final WeakHashMap<Player, 贴合> 上次 = new WeakHashMap<>();

    private 丝线贴合() {}
    static void 清除(Player p) { 上次.remove(p); }

    static List<Vec3> 支点(Player p, 丝线快照 state, Vec3 root, Vec3 end, float partial) {
        var bends = state.支点();
        var contact = state.接触().orElse(null);
        boolean released = contact == null;
        if (released) {
            var old = 上次.get(p);
            if (old == null) return bends;
            if (p.tickCount - old.时刻 > 插值上限 || !state.线根().equals(old.快照.线根())
                    || !state.固定点().equals(old.快照.固定点()) || !bends.equals(old.快照.支点())) {
                清除(p);
                return bends;
            }
            contact = old.快照.接触().orElseThrow();
        }
        var e = p.level().getEntity(contact.实体());
        if (e != null && end != null) {
            var box = e.getBoundingBox().move(e.getPosition(partial).subtract(e.position()));
            var shape = contact.解析(root, end, bends, box);
            if (shape.isPresent()) {
                if (!released) 上次.put(p, new 贴合(state, p.tickCount));
                return shape.get().插入(bends, contact.线段());
            }
        }
        清除(p);
        return bends;
    }
}
