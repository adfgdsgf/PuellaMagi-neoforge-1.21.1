package com.v2t.puellamagi.foundation.geometry;

import java.util.*;
import java.util.function.BiPredicate;

/** 按真实接触划分连通分量。切断前后使用同一组块的标识，原本独立的物体不会被误判为脱落。 */
public final class 连通结构 {
    private 连通结构() {}

    public static <T> List<List<T>> 分组(Collection<T> members, BiPredicate<T,T> touches) {
        var groups = new ArrayList<List<T>>();
        var left = new LinkedHashSet<>(members);
        while (!left.isEmpty()) {
            var group = new ArrayList<T>();
            group.add(left.removeFirst());
            for (int i=0; i<group.size(); i++) {
                for (var it=left.iterator(); it.hasNext();) {
                    var other = it.next();
                    if (touches.test(group.get(i),other)) {
                        group.add(other);
                        it.remove();
                    }
                }
            }
            groups.add(group);
        }
        return groups;
    }

    /** 每个原先相连的实体各自保留剩余体积最大的连通分量。 */
    public static <T> Set<T> 新脱落(Map<T,凸体> before, Map<T,凸体> after, double epsilon) {
        Set<T> loose = new LinkedHashSet<>();
        for (var old : 分组(before.keySet(),(a,b) -> before.get(a).有接面(before.get(b),epsilon))) {
            old.removeIf(key -> !after.containsKey(key));
            if (old.size()<2) continue;
            var groups = 分组(old,(a,b) -> after.get(a).有接面(after.get(b),epsilon));
            if (groups.size()==1) continue;
            var main = Collections.max(groups,Comparator.comparingDouble(group ->
                    group.stream().mapToDouble(key -> after.get(key).体积()).sum()));
            for (var group : groups) if (group!=main) loose.addAll(group);
        }
        return loose;
    }
}
