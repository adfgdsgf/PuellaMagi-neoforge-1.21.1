package com.v2t.puellamagi.foundation.physics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;

/** 同一位移下的并联分担。载荷可以是力或功，极限与载荷必须同量纲。 */
public record 并联承载<T>(double 余量, List<T> 留存) {
    public static <T> 并联承载<T> 分配(List<T> members, double load, ToDoubleFunction<T> weight,
                                      ToDoubleFunction<T> capacity, Consumer<T> broken) {
        var sorted = new ArrayList<>(members);
        sorted.sort(Comparator.comparingDouble(member -> capacity.applyAsDouble(member) / weight.applyAsDouble(member)));
        double total = 0;
        for (var member : sorted) total += weight.applyAsDouble(member);
        for (int i = 0; i < sorted.size(); i++) {
            var member = sorted.get(i);
            double share = weight.applyAsDouble(member);
            double limit = capacity.applyAsDouble(member);
            double assigned = i == sorted.size()-1 ? load : load * share / total;
            if (assigned < limit)
                return new 并联承载<>(load,sorted.subList(i,sorted.size()));
            // 只扣已破坏部分吸收的量。完好的部分留给调用方结算形变或回弹。
            load = Math.max(0,load-limit);
            total -= share;
            broken.accept(member);
        }
        return new 并联承载<>(load,List.of());
    }
}
