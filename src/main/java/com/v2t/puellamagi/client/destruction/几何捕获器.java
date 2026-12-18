package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.api.destruction.破坏切面;
import com.v2t.puellamagi.core.network.packets.c2s.残肢物化请求包;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import java.util.*;

/** 以真正写顶点的部件为准。共用模型的多次贴图绘制复用同一份裁剪，独立模型各自捕获。 */
public final class 几何捕获器 {
    private static final Map<Integer,几何捕获器> 实体表=new HashMap<>();
    private final Map<破坏切面,Map<String,Matrix4f>> 历史=new HashMap<>();
    private final Set<Integer> 已结算=new HashSet<>();
    private final Set<String> 已读=new HashSet<>();
    private final Map<破坏切面,掉落件推导器> 待结算=new LinkedHashMap<>();
    private final int id;
    private List<破坏切面> cuts=List.of();

    private 几何捕获器(int id) { this.id=id; }

    static 几何捕获器 开始(int id,List<破坏切面> cuts) {
        var capture=实体表.computeIfAbsent(id,几何捕获器::new);
        if (残缺网格缓存.是否脏(id)) {
            capture.cuts=List.copyOf(cuts);
            capture.历史.keySet().retainAll(cuts);
            capture.已读.clear();
            capture.待结算.clear();
            残缺网格缓存.清除(id);
        }
        return capture;
    }

    void 读取(ModelPart part,模型部件映射器.映射结果 mapping,Matrix4f inverseBase,Matrix4f pose) {
        String name=mapping.名字映射().get(part);
        if (name==null || 已读.contains(name)) return;
        var world=new Matrix4f(inverseBase).mul(pose);
        if (!world.isFinite() || world.determinant()==0) return;
        已读.add(name);
        var blocks=模型部件读取器.读取分块(part);
        if (blocks.isEmpty()) return;
        boolean changed=false;
        for (var cut:cuts) {
            // 即使当时未切到，也要固定该部件的命中姿态，防止第二刀时旧平面扫到新部位。
            var atHit=历史.computeIfAbsent(cut,k->new HashMap<>()).computeIfAbsent(name,k->world);
            var fragments=new ArrayList<残缺多边形>();
            for(int i=0;i<blocks.size();i++) {
                var result=定型切割.分开(blocks.get(i),cut,atHit);
                blocks.set(i,result.保留());
                if (result.掉落().isEmpty()) continue;
                var frozen = 定型切割.冻结(result.掉落(),atHit);
                fragments.addAll(frozen);
                if (!已结算.contains(cut.cutId()))
                    待结算.computeIfAbsent(cut,k->new 掉落件推导器()).加入(name,frozen,mapping.主体名().contains(name));
            }
            if (fragments.isEmpty()) continue;
            changed=true;
            残肢碎块缓存.设置(id,cut.cutId(),name,fragments);
        }
        if (changed) 残缺网格缓存.设置部件网格(id,name,blocks.stream().flatMap(List::stream).toList());
    }

    void 完成() {
        if (待结算.isEmpty()) return;
        for (var entry:待结算.entrySet()) {
            var cut=entry.getKey();
            if (!已结算.add(cut.cutId())) continue;
            for(var piece:entry.getValue().分组()) {
                网络工具.发送到服务端(new 残肢物化请求包(id,cut.cutId(),piece.名单(),piece.包围盒(),piece.体积()));
            }
        }
        待结算.clear();
    }

    public static void 清除实体(int id) { 实体表.remove(id); }
    public static void 清除全部() { 实体表.clear(); }
}
