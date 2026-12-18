package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.api.destruction.破坏切面;
import com.v2t.puellamagi.core.network.packets.c2s.残肢物化请求包;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import java.util.*;

/** 一帧收齐主体和覆盖层后整体结算。相同模型的重复贴图绘制只采集一次。 */
public final class 几何捕获器 {
    private record 部件(boolean 主体, List<List<残缺多边形>> 分块) {}
    private static final Map<Integer,几何捕获器> 实体表 = new HashMap<>();
    private final Map<破坏切面,Map<String,Matrix4f>> 历史 = new LinkedHashMap<>();
    private final Map<String,部件> 模型 = new LinkedHashMap<>();
    private final Set<Integer> 已结算 = new HashSet<>();
    private final int id;
    private boolean 有新几何;

    private 几何捕获器(int id) { this.id=id; }

    static 几何捕获器 开始(int id,List<破坏切面> cuts) {
        var capture=实体表.computeIfAbsent(id,几何捕获器::new);
        if (残缺网格缓存.是否脏(id)) {
            var old=new HashMap<>(capture.历史);
            capture.历史.clear();
            for (var cut:cuts) capture.历史.put(cut,old.getOrDefault(cut,new HashMap<>()));
            capture.模型.clear();
        }
        return capture;
    }

    void 读取(ModelPart part,模型部件映射器.映射结果 mapping,Matrix4f inverseBase,Matrix4f pose) {
        String name=mapping.名字映射().get(part);
        if (name==null || 模型.containsKey(name)) return;
        var world=new Matrix4f(inverseBase).mul(pose);
        if (!world.isFinite() || world.determinant()==0) return;
        模型.put(name,new 部件(mapping.主体名().contains(name),模型部件读取器.读取分块(part)));
        // 当时没切中的部件也需保留姿态，否则下一刀会使旧刀口扫到新位置。
        for (var matrices:历史.values()) matrices.putIfAbsent(name,world);
        有新几何=true;
    }

    void 完成() {
        if (!有新几何) return;
        有新几何=false;
        var structure=new 切割结构();
        模型.forEach((name,part) -> structure.加入(name,part.主体,part.分块));
        历史.forEach((cut,poses) -> {
            var fragments=structure.切开(cut,poses);
            if (fragments.isEmpty()) return;
            int index=cut.cutId();
            var severed=new 掉落件推导器();
            var unsupported=new 掉落件推导器();
            for (var block:fragments) {
                残肢碎块缓存.设置(id,index,block);
                if (!已结算.contains(index)) {
                    var group=block.脱落() ? unsupported : severed;
                    group.加入(block.标识(),block.网格(),block.来源().主体());
                }
            }
            // 两侧的盖板在断口处重合，但不能因此把断开的两块重新焊接。
            if (已结算.add(index)) {
                物化(index,severed);
                物化(index,unsupported);
            }
        });
        残缺网格缓存.提交(id,structure.剩余网格());
    }

    private void 物化(int index,掉落件推导器 group) {
        for (var piece:group.分组())
            网络工具.发送到服务端(new 残肢物化请求包(id,index,piece.名单(),piece.包围盒(),piece.体积()));
    }

    public static void 清除实体(int id) { 实体表.remove(id); }
    public static void 清除全部() { 实体表.clear(); }
}
