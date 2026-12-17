package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.foundation.geometry.区间;
import java.util.ArrayList;
import java.util.List;

/** 随波前扩展的有效角域，以半宽的比例表示。被挡住的区段始终保持分离。 */
public final class 波有效区间 {
    private List<区间> 区段 = List.of(new 区间(-1, 1));

    public void 遮挡(区间 obstacle) {
        var rest = new ArrayList<区间>();
        for (var segment : 区段) {
            var overlap = segment.交集(obstacle);
            if (overlap.isEmpty()) {
                rest.add(segment);
                continue;
            }
            var cut = overlap.get();
            if (segment.左() < cut.左()) rest.add(new 区间(segment.左(), cut.左()));
            if (cut.右() < segment.右()) rest.add(new 区间(cut.右(), segment.右()));
        }
        区段 = List.copyOf(rest);
    }

    public boolean 可见(区间 hit) {
        for (var part : 区段) if (part.交集(hit).isPresent()) return true;
        return false;
    }

    public List<区间> 有效段() { return 区段; }
    public boolean 是否全空() { return 区段.isEmpty(); }
}
