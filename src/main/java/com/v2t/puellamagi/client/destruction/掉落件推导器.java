package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.foundation.geometry.凸体;
import net.minecraft.world.phys.AABB;
import java.util.*;

/** 一个部件可含多个凸块。仅在掉落时按真实连通关系分组，覆盖层沿用同一规则。 */
final class 掉落件推导器 {
    private final Map<String,List<凸体>> parts = new LinkedHashMap<>();
    private final Set<String> solids = new HashSet<>();
    record 掉落件(List<String> 名单, AABB 包围盒, double 体积) {}

    void 加入(String name, List<残缺多边形> frozen, boolean primary) {
        if (primary) solids.add(name);
        parts.computeIfAbsent(name,k -> new ArrayList<>()).add(new 凸体(残缺多边形.面环(frozen)));
    }

    private boolean 相连(String first, String second) {
        for (var a:parts.get(first)) for (var b:parts.get(second))
            if (a.相接(b,残缺裁剪工具.EPSILON)) return true;
        return false;
    }

    List<掉落件> 分组() {
        var result = new ArrayList<掉落件>();
        var remaining = new LinkedHashSet<>(parts.keySet());
        while (!remaining.isEmpty()) {
            var group = new ArrayList<String>();
            group.add(remaining.removeFirst());
            for (int i=0;i<group.size();i++) {
                String part = group.get(i);
                for (var it=remaining.iterator();it.hasNext();) {
                    String candidate = it.next();
                    if (相连(part,candidate)) {
                        group.add(candidate);
                        it.remove();
                    }
                }
            }
            var box = group.stream().flatMap(name -> parts.get(name).stream())
                    .map(凸体::包围盒).reduce(AABB::minmax).orElseThrow();
            // 独立覆盖层参与接触和外形，不会把同一块实体再称一遍。
            boolean hasBody=group.stream().anyMatch(solids::contains);
            double volume=group.stream().filter(name -> !hasBody || solids.contains(name))
                    .flatMap(name -> parts.get(name).stream()).mapToDouble(凸体::体积).sum();
            result.add(new 掉落件(List.copyOf(group),box,volume));
        }
        return result;
    }
}
