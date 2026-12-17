package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** 让每条线保有自己的接触历史与收放时钟。只在集合或轨迹变化时同步。 */
final class 布线控制 {
    private final Map<Integer, 牵引控制> 在场 = new LinkedHashMap<>();

    void 更新(ServerPlayer p, 丝线 state) {
        在场.entrySet().removeIf(entry -> {
            if (state.连接().stream().anyMatch(line -> line.编号() == entry.getKey())) return false;
            entry.getValue().结束();
            return true;
        });
        for (var line : state.连接())
            在场.computeIfAbsent(line.编号(),key -> new 牵引控制()).更新(p,line,state.材料());
        发布(p,state);
    }

    private void 发布(ServerPlayer p, 丝线 state) {
        var frames = new ArrayList<线组快照.条目>();
        if (在场.isEmpty()) frames.add(new 线组快照.条目(0,丝线快照.准备.并股(state.材料().股数())));
        在场.forEach((id,control) -> frames.add(new 线组快照.条目(id,control.快照())));
        var image = new 线组快照(frames);
        if (!image.equals(p.getExistingData(ModCapabilities.丝线显现).orElse(null))) p.setData(ModCapabilities.丝线显现,image);
    }

    double 实际长度(ServerPlayer p, 连线 line) { return 在场.get(line.编号()).实际长度(p); }

    丝线 松开(ServerPlayer p, 丝线 state) {
        if (state.连接().isEmpty()) return state;
        int id = state.连接().getLast().编号();
        if (!state.手持() && 在场.size() > 1) {
            var eye = p.getEyePosition();
            var end = eye.add(p.getLookAngle().scale(丝线.最长()));
            var wall = p.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
            double nearest = Double.POSITIVE_INFINITY;
            for (var entry : 在场.entrySet()) {
                var hit = 路径扫掠.首次(eye,wall.getLocation(),.15,entry.getValue().路径()).orElse(null);
                if (hit == null || hit.时刻() >= nearest) continue;
                nearest = hit.时刻();
                id = entry.getKey();
            }
        }
        return state.松开(Set.of(id));
    }

    丝线 推进(ServerPlayer p, 丝线 state) {
        if (在场.isEmpty()) return state;
        var broken = new HashSet<Integer>();
        在场.forEach((id,control) -> {
            if (!control.推进(p,state.材料())) broken.add(id);
        });
        if (broken.isEmpty()) 发布(p,state);
        return state.松开(broken);
    }

    void 结束(ServerPlayer p) {
        在场.values().forEach(牵引控制::结束);
        在场.clear();
        p.removeData(ModCapabilities.丝线显现);
    }
}
