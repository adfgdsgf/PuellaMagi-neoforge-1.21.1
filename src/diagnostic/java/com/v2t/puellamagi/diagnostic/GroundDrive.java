package com.v2t.puellamagi.diagnostic;

import java.util.*;

/** 根据原轨迹计算保留下来的蹬地贡献。未观测到蹬地的相位只保留惯性。 */
final class GroundDrive {
    private final Map<String,double[]> strokes;
    private final double[] reference;

    GroundDrive(Map<String,double[]> strokes) {
        this.strokes=Map.copyOf(strokes);
        reference=new double[strokes.values().iterator().next().length];
        for (var values:this.strokes.values()) {
            if (values.length!=reference.length) throw new IllegalArgumentException("phase mismatch");
            for (int i=0;i<values.length;i++) {
                if (!Double.isFinite(values[i]) || values[i]<0) throw new IllegalArgumentException("invalid stroke");
                reference[i]+=values[i];
            }
        }
    }

    double[] remaining(Set<String> disabled) {
        var result=new double[reference.length];
        for (var entry:strokes.entrySet()) {
            if (disabled.contains(entry.getKey())) continue;
            for (int i=0;i<result.length;i++) result[i]+=entry.getValue()[i];
        }
        for (int i=0;i<result.length;i++) {
            if (reference[i]>0) result[i]/=reference[i];
        }
        return result;
    }
}
