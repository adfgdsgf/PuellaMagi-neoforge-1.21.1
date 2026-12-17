package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端选取;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 最近布设的一根接受收放。只允许最后一根有手持端，其余各线保持原锚点。 */
record 丝线(int 备线, 线材 材料, List<连线> 连接) {
    丝线 { 连接 = List.copyOf(连接); }
    static final 丝线 收回 = new 丝线(0, new 线材(1, 1), List.of());
    static 丝线 准备(int level) { return new 丝线(1, new 线材(1, level), List.of()); }
    static final double 最短 = .5;
    static double 最长() { return (double) 心之种配置.每段长度.get() * 心之种配置.最多段数.get(); }
    boolean 在场() { return 备线 > 0; }
    Optional<连线> 当前() { return 连接.isEmpty() ? Optional.empty() : Optional.of(连接.getLast()); }
    boolean 手持() { return !连接.isEmpty() && 连接.getLast().手持(); }

    int 段数() {
        return Math.max(备线, 连接.stream().mapToInt(line -> 线材.段数(line.维持长度())).sum());
    }

    int 占用() { return 材料.占用(段数()); }
    float 魔耗() { return 材料.魔耗(段数()); }

    丝线 松开(Set<Integer> ids) {
        return ids.isEmpty() ? this : new 丝线(备线,材料,连接.stream().filter(l -> !ids.contains(l.编号())).toList());
    }

    丝线 更新(连线 next) {
        var list = new ArrayList<>(连接);
        int index = 0;
        while (index < list.size() && list.get(index).编号() != next.编号()) index++;
        if (index == list.size()) list.add(next);
        else list.set(index, next);
        return new 丝线(备线,材料,list);
    }

    丝线 调整投入(int level) { return new 丝线(备线, new 线材(材料.股数(), level), 连接); }
    Optional<丝线> 改股(int delta) {
        if (!在场()) return Optional.empty();
        int next = Math.clamp(材料.股数() + delta, 1, 心之种配置.并股上限.get());
        return Optional.of(new 丝线(备线, new 线材(next, 材料.投入()), 连接));
    }

    Optional<丝线> 改长(int delta, 连线.操纵 mode, java.util.function.ToDoubleFunction<连线> length) {
        if (!在场() || mode == 连线.操纵.牵身 && !手持()) return Optional.empty();
        if (连接.isEmpty()) {
            int next = Math.clamp(备线 + delta, 1, 心之种配置.最多段数.get());
            return Optional.of(new 丝线(next, 材料, 连接));
        }
        var line = 连接.getLast();
        if (line.已断()) return Optional.empty();
        double base = line.随行() || line.方式() != mode ? length.applyAsDouble(line) : line.目标长度();
        return Optional.of(更新(line.收放(base + delta * 心之种配置.收放步长.get(), mode)));
    }

    private 线端 复用锚点(线端 hit) {
        if (!(hit instanceof 方块锚点 block)) return hit;
        for (var line : 连接) {
            if (line.已断()) continue;
            if (line.线根().isPresent() && line.线根().get().邻近(block)) return line.线根().get();
            if (line.线头() instanceof 方块锚点 head && head.邻近(block)) return head;
        }
        return hit;
    }

    Optional<丝线> 固定(ServerPlayer p) {
        if (!在场()) return Optional.empty();
        var hit = 线端选取.瞄准(p, 最长(), 手持()).map(this::复用锚点).orElse(null);
        if (hit == null) return Optional.empty();
        Optional<方块锚点> root = Optional.empty();
        int id = 当前().map(连线::编号).orElse(0);
        var head = hit;
        if (手持()) {
            if (!(hit instanceof 方块锚点 block)) return Optional.empty();
            root = Optional.of(block);
            head = 连接.getLast().线头();
        } else id++;
        var path = new 连线(id,root,head,最长()).解析(p).flatMap(pair -> pair.初始路径(p)).orElse(null);
        if (path == null) return Optional.empty();
        double span = 绕线路径.长度(path.起点(),path.终点(),path.支点());
        if (span < 最短 || span > 最长()) return Optional.empty();
        return Optional.of(更新(new 连线(id,root,head,span)));
    }
}
