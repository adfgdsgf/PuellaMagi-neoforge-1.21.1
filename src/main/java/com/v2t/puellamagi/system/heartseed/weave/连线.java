package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.线体分割;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.List;

/** 未固定的这一端由玩家持有，线头可以附在方块或移动目标上。 */
record 连线(int 编号, Optional<方块锚点> 线根, 线端 线头, double 目标长度, 操纵 方式, List<悬丝> 垂线) {
    连线 { 垂线 = List.copyOf(垂线); }
    连线(int id, Optional<方块锚点> root, 线端 head, double length) { this(id, root, head, length, 操纵.静置, List.of()); }

    enum 操纵 { 静置, 滚轮, 手势, 牵身 }

    boolean 手持() { return 线根.isEmpty() && !已断(); }
    boolean 随行() { return 手持() && 方式 == 操纵.静置; }

    连线 收放(double length, 操纵 mode) {
        return new 连线(编号, 线根, 线头, Math.clamp(length, 丝线.最短, 丝线.最长()), mode, List.of());
    }

    /** 随行时只有跨过计费段界才需要更新会话。每刻的精确路长由牵引控制采样。 */
    连线 随行(double span) {
        if (随行() && 线材.段数(span) == 线材.段数(目标长度)) return this;
        return new 连线(编号, 线根, 线头, span);
    }

    boolean 已断() { return !垂线.isEmpty(); }

    double 维持长度() {
        return 已断() ? Math.min(目标长度,垂线.stream().mapToDouble(悬丝::线长).sum()) : 目标长度;
    }

    Optional<连线> 保留(List<悬丝> pieces) {
        if (pieces.isEmpty()) return Optional.empty();
        return Optional.of(垂线.equals(pieces) ? this : new 连线(编号,线根,线头,目标长度,操纵.静置,pieces));
    }

    Optional<线端.落点> 解析(ServerPlayer p, 线体分割.原端 end) {
        if (end == 线体分割.原端.终点) return 线头.解析(p);
        return 线根.isPresent() ? 线根.get().解析(p) : Optional.of(线端.落点.手持(p));
    }

    record 两端(线端.落点 起, 线端.落点 止) {
        Optional<受载路径> 初始路径(ServerPlayer p) {
            return 绕线路径.求解(起.位置(),止.位置(),List.of(),new 方块碰撞(p))
                    .map(bends -> 受载路径.空载(起.位置(),止.位置(),bends));
        }
    }

    Optional<两端> 解析(ServerPlayer p) {
        var root = 解析(p,线体分割.原端.起点);
        return root.flatMap(a -> 线头.解析(p).map(b -> new 两端(a, b)));
    }

    boolean 同一条(连线 old) {
        return old != null && 线根.equals(old.线根) && 线头.equals(old.线头);
    }
}
