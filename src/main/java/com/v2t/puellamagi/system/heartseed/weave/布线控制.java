package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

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
        for (var line : state.连接())
            在场.computeIfAbsent(line.编号(),key -> new 牵引控制()).更新(p,line,state.材料());
        发布(p,state);
        var tails = new 悬丝.集合(state.连接().stream().flatMap(line -> line.垂线().stream()).toList());
        if (tails.各段().isEmpty()) p.removeData(ModCapabilities.连线悬丝);
        else if (!tails.equals(p.getExistingData(ModCapabilities.连线悬丝).orElse(null))) p.setData(ModCapabilities.连线悬丝,tails);
    }

    private void 发布(ServerPlayer p, 丝线 state) {
        var frames = new ArrayList<线组快照.条目>();
        for (var line : state.连接()) {
            if (!line.已断()) frames.add(new 线组快照.条目(line.编号(),在场.get(line.编号()).快照()));
        }
        if (state.当前().map(连线::已断).orElse(true))
            frames.add(new 线组快照.条目(0,丝线快照.准备.并股(state.材料().股数())));
        var image = new 线组快照(frames);
        if (!image.equals(p.getExistingData(ModCapabilities.丝线显现).orElse(null))) p.setData(ModCapabilities.丝线显现,image);
    }

    double 实际长度(ServerPlayer p, 连线 line) {
        var control = 在场.get(line.编号());
        return control == null ? line.目标长度() : control.实际长度(p);
    }

    丝线 拖动(ServerPlayer p, 丝线 state, 连线 line, Vec3 drive) {
        var control = 在场.get(line.编号());
        if (control == null) return state;
        double stroke = control.甩动行程(p,drive);
        if (stroke <= 0) return state;
        return state.更新(line.收放(control.实际长度(p) - stroke, 连线.操纵.手势));
    }

    丝线 松开(ServerPlayer p, 丝线 state) {
        if (state.连接().isEmpty()) return state;
        int id = state.连接().getLast().编号();
        if (!state.手持() && 在场.size() > 1) {
            var eye = p.getEyePosition();
            var end = eye.add(p.getLookAngle().scale(丝线.最长()));
            var wall = p.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
            double nearest = Double.POSITIVE_INFINITY;
            for (var entry : 在场.entrySet()) {
                var hit = 路径扫掠.首次(eye,wall.getLocation(),牵引选取.选线半径,entry.getValue().路径()).orElse(null);
                if (hit == null || hit.时刻() >= nearest) continue;
                nearest = hit.时刻();
                id = entry.getKey();
            }
        }
        return state.松开(Set.of(id));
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
