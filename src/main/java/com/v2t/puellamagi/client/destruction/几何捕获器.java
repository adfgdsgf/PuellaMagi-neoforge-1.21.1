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
    private final LinkedHashMap<破坏切面,Map<String,Matrix4f>> 历史 = new LinkedHashMap<>();
    private final Map<String,部件> 模型 = new LinkedHashMap<>();
    private final Set<Integer> 已结算 = new HashSet<>();
    private final int id;
    private boolean 有新几何;
    private boolean 记录遗体,已经交接;
    private final Map<String,Matrix4f> 最终姿态=new LinkedHashMap<>();

    /** 反射枚举的可选部件未必参与了实际绘制，只有已捕获的主体几何能够承重。 */
    static boolean 有主体几何(int id,String name) {
        var capture=实体表.get(id);
        if (capture==null || name==null) return false;
        var part=capture.模型.get(name);
        return part!=null && part.主体;
    }

    static boolean 需要采集(int id,boolean dead) {
        var capture=实体表.get(id);
        return dead ? capture==null || !capture.已经交接 : capture!=null && !capture.待捕获.isEmpty();
    }

    void 记录遗体() { if (!已经交接 && 残肢碎块缓存.启用()) 记录遗体=true; }
    private final Set<Integer> 待捕获=new HashSet<>();
    private 模型骨架 骨架;
    private Matrix4f 局部;
    private float 偏航;

    static void 更新修复(int id) {
        var capture=实体表.get(id);
        if (capture!=null) capture.有新几何=true;
    }

    static void 新命中(int id,int index) {
        实体表.computeIfAbsent(id,几何捕获器::new).待捕获.add(index);
    }

    private 几何捕获器(int id) { this.id=id; }

    static 几何捕获器 开始(int id,List<破坏切面> cuts,模型部件映射器.映射结果 mapping,Matrix4f local,float yaw) {
        var capture=实体表.computeIfAbsent(id,几何捕获器::new);
        if (残缺网格缓存.是否脏(id)) {
            var old=new HashMap<>(capture.历史);
            capture.历史.clear();
            for (var cut:cuts) capture.历史.put(cut,old.getOrDefault(cut,new HashMap<>()));
            capture.模型.clear();
            capture.骨架=new 模型骨架(mapping);
            capture.局部=new Matrix4f(local);
            capture.偏航=yaw;
        }
        return capture;
    }

    void 读取(ModelPart part,模型部件映射器.映射结果 mapping,Matrix4f inverseBase,Matrix4f pose) {
        String name=mapping.名字映射().get(part);
        if (name==null || (!记录遗体 && 模型.containsKey(name))) return;
        var world=new Matrix4f(inverseBase).mul(pose);
        if (!world.isFinite() || world.determinant()==0) return;
        if (记录遗体) 最终姿态.putIfAbsent(name,world);
        if (模型.containsKey(name)) return;
        模型.put(name,new 部件(mapping.主体名().contains(name),模型部件读取器.读取分块(part)));
        // 当时没切中的部件也需保留姿态，否则下一刀会使旧刀口扫到新位置。
        历史.forEach((cut,matrices) -> matrices.computeIfAbsent(name,k ->
                待捕获.contains(cut.cutId()) ? 模型骨架.命中姿态(偏航,cut.存储偏航(),world)
                        : 骨架.复原(name,cut.存储偏航(),局部)));
        有新几何=true;
    }

    void 完成() {
        更新网格();
        if (!记录遗体 || 最终姿态.isEmpty() || 历史.isEmpty()) return;
        int index=历史.lastEntry().getKey().cutId();
        var kept=new HashMap<String,List<残缺多边形>>();
        最终姿态.keySet().forEach(name -> kept.put(name,残缺网格缓存.获取部件网格(id,name)));
        交接(index,最终姿态,kept,true);
        最终姿态.clear();
        记录遗体=false;
        已经交接=true;
    }

    private void 交接(int index,Map<String,Matrix4f> poses,Map<String,List<残缺多边形>> keptMeshes,boolean send) {
        var body=new 掉落件推导器();
        poses.forEach((name,pose) -> {
            var part=模型.get(name);
            var kept=keptMeshes.get(name);
            var mesh=kept!=null ? kept : part.分块.stream().flatMap(List::stream).toList();
            if (mesh.isEmpty()) return;
            String key="="+name;
            var block=new 切割结构.碎块(new 切割结构.块(name,0,part.主体),定型切割.冻结(mesh,pose),false);
            残肢碎块缓存.设置(id,index,key,block);
            body.加入(key,block.网格(),part.主体);
        });
        if (send) body.整体().ifPresent(piece -> 发送(index,piece,true));
    }

    private 切割结构 完整模型() {
        var structure=new 切割结构();
        模型.forEach((name,part) -> structure.加入(name,part.主体,part.分块));
        return structure;
    }

    private void 更新网格() {
        if (!有新几何) return;
        有新几何=false;
        var structure=完整模型();
        var data=残缺客户端缓存.获取(id);
        if (data==null) return;
        for (var entry:历史.entrySet()) {
            var cut=entry.getKey();
            var poses=entry.getValue();
            int index=cut.cutId();
            boolean rebirth=data.重构分界(index);
            var fragments=structure.切开(cut,poses,骨架.参考姿态(),rebirth ? 0 : data.恢复比例(index));
            boolean first=已结算.add(index) && 残肢碎块缓存.启用();
            boolean send=待捕获.contains(index);
            if (rebirth) {
                // 分离前的身体只结算一次。新体的生长边界绝不产生新的掉落件。
                if (first) 交接(index,poses,structure.剩余网格(),send);
                structure=完整模型();
                var neutral=new LinkedHashMap<String,Matrix4f>();
                模型.keySet().forEach(name -> neutral.put(name,骨架.复原(name,cut.存储偏航(),局部)));
                structure.切开(data.新生切面(cut),neutral,骨架.参考姿态(),0);
            }
            if (!first || fragments.isEmpty()) continue;
            var severed=new 掉落件推导器();
            var unsupported=new 掉落件推导器();
            for (var block:fragments) {
                残肢碎块缓存.设置(id,index,block);
                if (send) {
                    var group=block.脱落() ? unsupported : severed;
                    group.加入(block.标识(),block.网格(),block.来源().主体());
                }
            }
            // 两侧的盖板在断口处重合，但不能因此把断开的两块重新焊接。
            if (send) {
                物化(index,severed);
                物化(index,unsupported);
            }
        }
        待捕获.clear();
        残缺网格缓存.提交(id,structure.剩余网格());
    }

    private void 物化(int index,掉落件推导器 group) {
        for (var piece:group.分组()) 发送(index,piece,false);
    }

    private void 发送(int index,掉落件推导器.掉落件 piece,boolean corpse) {
        if (piece.体积()>0) 网络工具.发送到服务端(
                new 残肢物化请求包(id,index,piece.名单(),piece.包围盒(),piece.体积(),corpse));
    }

    public static void 清除实体(int id) { 实体表.remove(id); }
    public static void 清除全部() { 实体表.clear(); }
}
