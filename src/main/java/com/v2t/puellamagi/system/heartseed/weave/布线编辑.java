package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.operation.运用规则;
import com.mojang.datafixers.util.Either;
import net.minecraft.network.chat.Component;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.foundation.world.交互工具;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端选取;
import net.minecraft.server.level.ServerPlayer;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;

/** 每条边独立持有长度和接触历史。串联只需共享端点，编辑只替换命中的边。 */
final class 布线编辑 {
    private final 布线控制 现场;

    布线编辑(布线控制 scene) { 现场 = scene; }

    private record 选段(连线 线, 线端 近端, 线端 远端) {}

    private Optional<选段> 选取(ServerPlayer p, 丝线 state) {
        var group = p.getExistingData(模组附件.丝线显现).orElse(线组快照.准备);
        var ray = 交互工具.准星(p,丝线.最长(),e -> true);
        var pick = 牵引选取.选取(p,group,frame -> !frame.手持(),ray);
        return state.连接().stream().filter(line -> line.编号() == pick.编号()).findFirst().map(line -> {
            var root = line.线根().orElseThrow();
            return pick.靠根() ? new 选段(line,root,line.线头()) : new 选段(line,line.线头(),root);
        });
    }

    private Either<连线,Component> 连接(ServerPlayer p, int id, Optional<线端> root, 线端 head, OptionalDouble cap, 线材 material) {
        if (root.filter(head::同体).isPresent()) return Either.right(Component.translatable("heart.thread_path"));
        // 只有一端是实体时把它放在线头，保证从任一方向布线都能用甩动牵引。
        if (head instanceof 方块锚点 && root.isPresent() && !(root.get() instanceof 方块锚点)) {
            var swap = head;
            head = root.get();
            root = Optional.of(swap);
        }
        var previous = 现场.继承支点(id,head);
        var path = new 连线(id,root,head,丝线.最长(),material).解析(p).flatMap(pair -> pair.布设(p,previous,material.物性().半径())).orElse(null);
        if (path == null) return Either.right(Component.translatable("heart.thread_path"));
        double span = 绕线路径.长度(path.起点(),path.终点(),path.支点());
        // 交接时不允许一瞬间把短线撑断。拒绝操作时保留原连接和费用。
        if (span > Math.min(丝线.最长(),cap.orElse(Double.POSITIVE_INFINITY)))
            return Either.right(Component.translatable("heart.thread_limit"));
        double length = 现场.接续长度(p,id,Math.max(丝线.最短,span));
        return Either.left(new 连线(id,root,head,length,连线.收放方式.静置,java.util.List.of(),cap,material));
    }

    运用规则.带反馈操作<ServerPlayer,丝线> 连线(boolean chain) {
        return (p,state) -> {
            if(!state.在场()) return Either.right(Component.translatable("heart.thread_miss"));
            // 手上的旧线只限制两锚点之间的实际路径，不能缩短玩家指向第二个锚点的视距。
            var aimed=线端选取.瞄准(p,丝线.最长()).map(state::复用锚点);
            var hit=aimed.orElse(null);
            if(chain && state.待接().isEmpty() && (hit==null || hit instanceof 方块锚点))
                hit=选取(p,state).map(选段::近端).orElse(hit);
            if(hit==null) return Either.right(Component.translatable("heart.thread_miss"));
            var pending=chain ? state.可续接(hit,端 -> 端.解析(p).isPresent()).orElse(null) : null;
            if(pending!=null)
                return 连接(p,pending.编号(),Optional.of(hit),pending.线头(),pending.限长(),pending.材料()).mapLeft(state::更新);
            return 连接(p,state.新编号(),Optional.empty(),hit,OptionalDouble.empty(),丝线开发.读取(p).当前参数().生成(state.出线()))
                    .mapLeft(line -> chain ? state.起笔(line) : state.更新(line));
        };
    }

    Optional<丝线> 牵回(ServerPlayer p, 丝线 state, boolean cut) {
        if (!state.在场()) return Optional.empty();
        if(cut) {
            var hit=牵引选取.解除目标(p);
            if(hit.残段()!=null) return Optional.of(state.解除(hit));
        }
        return 选取(p,state).flatMap(pick -> {
            var line = pick.线();
            // 剪接保留准星所在半段。普通牵回优先解除方块端，保留拴住的生物。
            var keep = cut || !(pick.近端() instanceof 方块锚点) ? pick.近端() : pick.远端();
            return 连接(p,line.编号(),Optional.empty(),keep,line.限长(),line.材料())
                    .left().map(next -> state.松开(Set.of(line.编号())).更新(next));
        });
    }

    private Optional<连线> 操作对象(ServerPlayer p, 丝线 state, boolean heldOnly) {
        var group = p.getExistingData(模组附件.丝线显现).orElse(线组快照.准备);
        var pick = 牵引选取.选择(p,group,frame -> !heldOnly || frame.手持());
        return state.连接().stream().filter(line -> line.编号() == pick.编号()).findFirst();
    }

    Optional<丝线> 改长(ServerPlayer p, 丝线 state, int delta, 连线.收放方式 mode) {
        if (!state.在场()) return Optional.empty();
        boolean self = mode == 连线.收放方式.牵身;
        if (!self && state.连接().isEmpty()) return state.改备线(delta);
        return 操作对象(p,state,self).map(line -> {
            double base = line.随行() || line.方式() != mode ? 现场.实际长度(p,line) : line.目标长度();
            return state.更新(line.收放(base + delta * 心之种配置.收放步长.get(),mode));
        });
    }

    Optional<丝线> 松开(ServerPlayer p, 丝线 state) {
        if (!state.在场()) return Optional.empty();
        var hit=牵引选取.解除目标(p);
        if(hit.编号()!=0) return Optional.of(state.解除(hit));
        // 有残段时禁止单线兜底抢走准星，避免选空误删其他连接。
        if(state.连接().stream().anyMatch(连线::已断)) return Optional.empty();
        return 操作对象(p,state,false).or(state::待接).map(line -> state.松开(Set.of(line.编号())));
    }

    Optional<丝线> 限长(ServerPlayer p, 丝线 state, int delta) {
        if (!state.在场()) return Optional.empty();
        return 操作对象(p,state,false).map(line -> {
            // 首次限长可直接卡在当前放出量，后续滚动按原步长微调。
            double cap = line.上限() + delta * 心之种配置.收放步长.get();
            if (delta < 0 && line.限长().isEmpty() && line.随行()) {
                double span = 现场.实际长度(p,line);
                if (span < line.上限()) cap = span;
            }
            return state.更新(line.改限长(cap));
        });
    }
}
