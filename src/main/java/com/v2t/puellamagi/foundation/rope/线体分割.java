package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 先在材料上产生断口，再由约束决定每一段可以留住哪一部分。里程按原路径从小到大排列。 */
public final class 线体分割 {
    private 线体分割() {}

    public record 片段(double 起, double 止, boolean 起端断开, boolean 止端断开) {
        public double 长度() { return 止-起; }
    }

    public static List<片段> 切开(double length, List<Double> cuts) {
        var result = new ArrayList<片段>();
        double start = 0;
        boolean broken = false;
        for (double cut : cuts) {
            if (!Double.isFinite(cut) || cut<start || cut>length)
                throw new IllegalArgumentException("Cut outside ordered path");
            if (cut>start) result.add(new 片段(start,cut,broken,true));
            start=cut;
            broken=true;
        }
        if (start<length) result.add(new 片段(start,length,broken,false));
        return List.copyOf(result);
    }

    public enum 原端 { 起点, 终点, 无 }

    /** 有原端时统一从原端排到断头。位置重合不代表材料首尾焊接。 */
    public record 残段(原端 继承, List<Vec3> 路径, double 占比) {
        public 残段 { 路径 = List.copyOf(路径); }
    }

    /** 支撑消失没有切断材料。以仍在的端点为首，保留整段及其原始朝向。 */
    public static 残段 解除约束(List<Vec3> points,boolean root,boolean tip) {
        if(root && tip) throw new IllegalArgumentException("两端都仍在支撑");
        return new 残段(root ? 原端.起点 : tip ? 原端.终点 : 原端.无,
                tip ? points.reversed() : points,1);
    }

    public static List<残段> 断开(List<Vec3> points, List<Double> cuts) {
        return 断开(new 弧长路径(points),cuts);
    }

    public static List<残段> 断开(弧长路径 path, List<Double> cuts) {
        if (cuts.isEmpty()) throw new IllegalArgumentException("Missing cut");
        var result = new ArrayList<残段>();
        for (var piece : 切开(path.长度(),cuts)) {
            var end = !piece.起端断开 ? 原端.起点 : !piece.止端断开 ? 原端.终点 : 原端.无;
            var part = end == 原端.终点 ? path.截取(piece.止,piece.起) : path.截取(piece.起,piece.止);
            if (part.size() > 1) result.add(new 残段(end,part,piece.长度()/path.长度()));
        }
        return List.copyOf(result);
    }
}
