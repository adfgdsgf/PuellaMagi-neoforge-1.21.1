package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import com.v2t.puellamagi.foundation.rope.弧长路径;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端选取;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;

/** 每条边独立持有长度和接触历史。串联只需共享端点，编辑只替换命中的边。 */
final class 布线编辑 {
    private final 布线控制 现场;

    布线编辑(布线控制 scene) { 现场 = scene; }

    private record 选段(连线 线, 线端 近端, 线端 远端) {}

    private Optional<选段> 选取(ServerPlayer p, 丝线 state) {
        var eye = p.getEyePosition();
        var end = eye.add(p.getLookAngle().scale(丝线.最长()));
        var stop = p.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getLocation();
        double nearest = Double.POSITIVE_INFINITY;
        选段 selected = null;
        for (var line : state.连接()) {
            if (line.已断() || line.手持()) continue;
            var points = 现场.路径(line);
            if (points.size() < 2) continue;
            var hit = 路径扫掠.首次(eye,stop,牵引选取.选线半径,points).orElse(null);
            if (hit == null || hit.时刻() >= nearest) continue;
            nearest = hit.时刻();
            var root = line.线根().orElseThrow();
            var head = line.线头();
            selected = hit.里程() <= new 弧长路径(points).长度() * .5
                    ? new 选段(line,root,head) : new 选段(line,head,root);
        }
        if (selected != null) return Optional.of(selected);
        // 方块表面的结很小，也允许直接点中已经连接的实体。
        var hit = 线端选取.瞄准(p,丝线.最长(),null).map(state::复用锚点).orElse(null);
        if (hit == null) return Optional.empty();
        for (var line : state.连接().reversed()) {
            if (line.已断() || line.手持()) continue;
            var root = line.线根().orElseThrow();
            if (hit.equals(root)) return Optional.of(new 选段(line,root,line.线头()));
            if (hit.equals(line.线头())) return Optional.of(new 选段(line,line.线头(),root));
        }
        return Optional.empty();
    }

    private Optional<连线> 连接(ServerPlayer p, int id, Optional<线端> root, 线端 head, OptionalDouble cap) {
        if (root.filter(head::equals).isPresent()) return Optional.empty();
        // 只有一端是实体时把它放在线头，保证从任一方向布线都能用甩动牵引。
        if (head instanceof 方块锚点 && root.isPresent() && !(root.get() instanceof 方块锚点)) {
            var swap = head;
            head = root.get();
            root = Optional.of(swap);
        }
        var previous = 现场.继承支点(id,head);
        var path = new 连线(id,root,head,丝线.最长()).解析(p).flatMap(pair -> pair.布设(p,previous)).orElse(null);
        if (path == null) return Optional.empty();
        double span = 绕线路径.长度(path.起点(),path.终点(),path.支点());
        // 交接时不允许一瞬间把短线撑断。拒绝操作时保留原连接和费用。
        if (span < 丝线.最短 || span > Math.min(丝线.最长(),cap.orElse(Double.POSITIVE_INFINITY))) return Optional.empty();
        return Optional.of(new 连线(id,root,head,span,连线.操纵.静置,java.util.List.of(),cap));
    }

    private Optional<丝线> 起线(ServerPlayer p, 丝线 state, 线端 head) {
        return 连接(p,state.新编号(),Optional.empty(),head,OptionalDouble.empty()).map(state::更新);
    }

    Optional<丝线> 固定(ServerPlayer p, 丝线 state, boolean chain) {
        if (!state.在场()) return Optional.empty();
        var held = state.当前().filter(连线::手持).orElse(null);
        if (chain && held == null) {
            var selected = 选取(p,state);
            if (selected.isPresent()) return 起线(p,state,selected.get().近端());
        }
        var hit = 线端选取.瞄准(p,丝线.最长(),held == null ? null : held.线头()).map(state::复用锚点).orElse(null);
        if (hit == null) return Optional.empty();
        if (held == null) return 起线(p,state,hit);
        var fixed = 连接(p,held.编号(),Optional.of(hit),held.线头(),held.限长()).map(state::更新);
        return chain ? fixed.flatMap(next -> 起线(p,next,hit)) : fixed;
    }

    Optional<丝线> 牵回(ServerPlayer p, 丝线 state, boolean cut) {
        if (!state.在场() || state.手持()) return Optional.empty();
        return 选取(p,state).flatMap(pick -> {
            var line = pick.线();
            // 剪接保留准星所在半段。普通牵回优先解除方块端，保留拴住的生物。
            var keep = cut || !(pick.近端() instanceof 方块锚点) ? pick.近端() : pick.远端();
            return 连接(p,line.编号(),Optional.empty(),keep,line.限长())
                    .map(next -> state.松开(Set.of(line.编号())).更新(next));
        });
    }

    Optional<丝线> 松开(ServerPlayer p, 丝线 state) {
        if (!state.在场()) return Optional.empty();
        var line = state.手持() ? state.当前() : 选取(p,state).map(选段::线).or(state::当前);
        return Optional.of(line.map(l -> state.松开(Set.of(l.编号()))).orElse(state));
    }

    Optional<丝线> 限长(ServerPlayer p, 丝线 state, int delta) {
        if (!state.在场()) return Optional.empty();
        var line = state.手持() ? state.当前() : 选取(p,state).map(选段::线);
        return line.map(l -> state.更新(l.改限长(l.上限() + delta * 心之种配置.收放步长.get())));
    }
}
