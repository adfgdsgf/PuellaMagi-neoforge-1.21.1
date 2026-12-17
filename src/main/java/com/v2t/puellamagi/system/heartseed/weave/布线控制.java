package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

/** 让每条线保有自己的接触历史与收放时钟。只在集合或轨迹变化时同步。 */
final class 布线控制 {
    private final Map<Integer, 牵引控制> 在场 = new LinkedHashMap<>();

    void 更新(ServerPlayer p, 丝线 state) {
        var ids = state.连接().stream().map(连线::编号).collect(java.util.stream.Collectors.toSet());
        在场.entrySet().removeIf(entry -> {
            if (ids.contains(entry.getKey())) return false;
            entry.getValue().结束();
            return true;
        });
        for (var line : state.连接()) {
            var control = 在场.computeIfAbsent(line.编号(),key -> new 牵引控制());
            if (line.限长().isPresent() && (control.快照().限长() != line.上限() || !control.已限长()))
                p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        String.format(java.util.Locale.ROOT,"↔ %.1f",line.上限())),true);
            control.更新(p,line,state.材料());
        }
        发布(p,state);
        var tails = new 悬丝.集合(state.连接().stream().flatMap(line -> line.垂线().stream()).toList());
        if (tails.各段().isEmpty()) p.removeData(ModCapabilities.连线悬丝);
        else if (!tails.equals(p.getExistingData(ModCapabilities.连线悬丝).orElse(null))) p.setData(ModCapabilities.连线悬丝,tails);
    }

    private void 发布(ServerPlayer p, 丝线 state) {
        var frames = new ArrayList<线组快照.条目>();
        for (var line : state.连接()) {
            if (!line.已断()) frames.add(new 线组快照.条目(line.编号(),在场.get(line.编号()).快照(),
                    line.方式() instanceof 连线.甩动));
        }
        if (state.当前().map(连线::已断).orElse(true))
            frames.add(new 线组快照.条目(0,丝线快照.准备.并股(state.材料().股数())));
        var image = new 线组快照(frames,state.在场());
        if (!image.equals(p.getExistingData(ModCapabilities.丝线显现).orElse(null))) p.setData(ModCapabilities.丝线显现,image);
    }

    double 实际长度(ServerPlayer p, 连线 line) {
        var control = 在场.get(line.编号());
        return control == null ? line.目标长度() : control.实际长度(p);
    }

    丝线 拖动(ServerPlayer p, 丝线 state, 连线 line, 拖动输入 drive) {
        var control = 在场.get(line.编号());
        if (control == null) return state;
        // 起摆只锁住当前线长。连续甩动按刻提交，停手后的惯性来自实体自身。
        return state.更新(line.收放(control.实际长度(p),new 连线.甩动(drive,p.level().getGameTime())));
    }

    List<Vec3> 路径(连线 line) {
        var control = 在场.get(line.编号());
        return control == null ? List.of() : control.路径();
    }

    List<Vec3> 继承支点(int id, 线端 head) {
        var control = 在场.get(id);
        return control == null ? List.of() : control.继承支点(head);
    }

    丝线 推进(ServerPlayer p, 丝线 state) {
        if (在场.isEmpty()) return state;
        var active = new ArrayList<连线>();
        for (var line : state.连接()) 在场.get(line.编号()).推进(p,state.材料()).ifPresent(active::add);
        if (!active.equals(state.连接())) return new 丝线(state.备线(),state.材料(),active);
        发布(p,state);
        return state;
    }

    void 结束(ServerPlayer p) {
        在场.values().forEach(牵引控制::结束);
        在场.clear();
        p.removeData(ModCapabilities.丝线显现);
        p.removeData(ModCapabilities.连线悬丝);
    }
}
