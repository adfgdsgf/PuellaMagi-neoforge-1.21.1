package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.api.destruction.破坏切面;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;

/** 自有骨架只求可见网格，逐凸块沿用定型切割与封口，不参与残肢物化。 */
public final class 骨架切割 {
    private 骨架切割() {}
    public record 块(String 骨名,int 序号) {}

    public static void 切开(Map<块,List<残缺多边形>> mesh, 破坏切面 cut, Map<String,Matrix4f> poses, float healed) {
        if (healed>=1) return;
        double restored = 定型切割.恢复距离(mesh, cut, key -> poses.get(key.骨名), healed);
        mesh.replaceAll((key,faces) -> 定型切割.分开(faces,cut,poses.get(key.骨名),restored).保留());
    }
}
