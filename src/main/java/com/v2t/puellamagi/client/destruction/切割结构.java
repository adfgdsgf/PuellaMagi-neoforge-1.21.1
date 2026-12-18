package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.api.destruction.破坏切面;
import com.v2t.puellamagi.foundation.geometry.凸体;
import com.v2t.puellamagi.foundation.geometry.连通结构;
import org.joml.Matrix4f;
import java.util.*;

/** 一块对应模型的一个凸块，绑定同一骨骼的多块几何也可以彼此分离。 */
final class 切割结构 {
    record 块(String 部件, int 序号, boolean 主体) {}
    record 碎块(块 来源, List<残缺多边形> 网格, boolean 脱落) {
        String 标识() { return 来源.部件()+"#"+来源.序号()+(脱落 ? "+" : "-"); }
    }
    private final Map<块,List<残缺多边形>> 留存 = new LinkedHashMap<>();
    private final Set<String> 改变 = new LinkedHashSet<>();

    void 加入(String name, boolean primary, List<List<残缺多边形>> blocks) {
        for (int i=0;i<blocks.size();i++) {
            if (!blocks.get(i).isEmpty()) 留存.put(new 块(name,i,primary),blocks.get(i));
        }
    }

    /** 每一刀都以命中时的同一套矩阵比较切前与切后，避免把活动关节误当作断口。 */
    List<碎块> 切开(破坏切面 cut, Map<String,Matrix4f> poses) {
        return 切开(cut,poses,poses,0);
    }

    List<碎块> 切开(破坏切面 cut, Map<String,Matrix4f> poses, Map<String,Matrix4f> rest,float healed) {
        if (healed>=1) return List.of();
        double restored = 定型切割.恢复距离(留存, cut, key -> poses.get(key.部件), healed);
        var direct = new ArrayList<碎块>();
        var previous = new LinkedHashMap<>(留存);
        for (var it=留存.entrySet().iterator();it.hasNext();) {
            var entry = it.next();
            var key = entry.getKey();
            var pose = poses.get(key.部件);
            var split = 定型切割.分开(entry.getValue(),cut,pose,restored);
            if (split.掉落().isEmpty()) continue;
            direct.add(new 碎块(key,定型切割.冻结(split.掉落(),pose),false));
            改变.add(key.部件);
            if (split.保留().isEmpty()) it.remove();
            else entry.setValue(split.保留());
        }
        if (direct.isEmpty()) return List.of();

        var before = new LinkedHashMap<块,凸体>();
        var after = new LinkedHashMap<块,凸体>();
        var layers = new LinkedHashMap<块,凸体>();
        var frozen = new LinkedHashMap<块,List<残缺多边形>>();
        for (var entry:previous.entrySet()) {
            var key = entry.getKey();
            var pose = rest.get(key.部件);
            var old = entry.getValue();
            var remaining = 留存.get(key);
            if (remaining!=null) {
                var mesh = 定型切割.冻结(remaining,pose);
                frozen.put(key,定型切割.冻结(remaining,poses.get(key.部件)));
                (key.主体 ? after : layers).put(key,new 凸体(残缺多边形.面环(mesh)));
            }
            if (key.主体) before.put(key,remaining==old ? after.get(key) :
                    new 凸体(残缺多边形.面环(定型切割.冻结(old,pose))));
        }
        var loose = 连通结构.新脱落(before,after,残缺裁剪工具.EPSILON);
        // 外观层不能替身体承力，只有失去所有主体接触的覆盖块跟随脱落。
        for (var entry:layers.entrySet()) {
            var layer=entry.getValue();
            boolean attached=false, lost=false;
            for (var body:after.entrySet()) {
                if (!layer.相接(body.getValue(),残缺裁剪工具.EPSILON)) continue;
                if (loose.contains(body.getKey())) lost=true;
                else attached=true;
            }
            if (!attached && (lost || before.values().stream().anyMatch(b -> layer.相接(b,残缺裁剪工具.EPSILON))))
                loose.add(entry.getKey());
        }
        for (var key:loose) {
            direct.add(new 碎块(key,frozen.get(key),true));
            改变.add(key.部件);
            留存.remove(key);
        }
        return direct;
    }

    Map<String,List<残缺多边形>> 剩余网格() {
        Map<String,List<残缺多边形>> result = new LinkedHashMap<>();
        for (var name:改变) result.put(name,new ArrayList<>());
        留存.forEach((key,mesh) -> {
            if (改变.contains(key.部件)) result.get(key.部件).addAll(mesh);
        });
        return result;
    }
}
