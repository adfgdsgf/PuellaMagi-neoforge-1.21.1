package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.线体分割;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.List;

/** 未固定的这一端由玩家持有，线头可以附在方块或移动目标上。 */
record 连线(int 编号, Optional<方块锚点> 线根, 线端 线头, double 目标长度, boolean 跟手, List<悬丝> 垂线) {
    连线 { 垂线 = List.copyOf(垂线); }
    连线(int id, Optional<方块锚点> root, 线端 head, double length) { this(id, root, head, length, false, List.of()); }

    连线 拖动(double length, float axis, double limit, double maximum) {
        double target = Math.clamp(length - axis * limit, 丝线.最短, maximum);
        return new 连线(编号, 线根, 线头, target, true, List.of());
    }

    boolean 已断() { return !垂线.isEmpty(); }

    double 维持长度() {
        return 已断() ? Math.min(目标长度,垂线.stream().mapToDouble(悬丝::线长).sum()) : 目标长度;
    }

    Optional<连线> 保留(List<悬丝> pieces) {
        if (pieces.isEmpty()) return Optional.empty();
        return Optional.of(垂线.equals(pieces) ? this : new 连线(编号,线根,线头,目标长度,false,pieces));
    }

    Optional<线端.落点> 解析(ServerPlayer p, 线体分割.原端 end) {
        if (end == 线体分割.原端.终点) return 线头.解析(p);
        return 线根.isPresent() ? 线根.get().解析(p) : Optional.of(线端.落点.手持(p));
    }

    record 两端(线端.落点 起, 线端.落点 止) {}

    Optional<两端> 解析(ServerPlayer p) {
        var root = 解析(p,线体分割.原端.起点);
        return root.flatMap(a -> 线头.解析(p).map(b -> new 两端(a, b)));
    }

    boolean 同一条(连线 old) {
        return old != null && 线根.equals(old.线根) && 线头.equals(old.线头);
    }
}
