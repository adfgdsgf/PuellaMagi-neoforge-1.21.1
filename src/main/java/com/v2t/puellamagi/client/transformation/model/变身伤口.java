package com.v2t.puellamagi.client.transformation.model;

import com.v2t.puellamagi.api.destruction.破坏切面;
import com.v2t.puellamagi.client.destruction.残缺多边形;
import com.v2t.puellamagi.client.destruction.残缺客户端缓存;
import com.v2t.puellamagi.client.destruction.残缺顶点;
import com.v2t.puellamagi.client.destruction.骨架切割;
import com.v2t.puellamagi.client.destruction.骨架切割.块;
import net.minecraft.client.player.AbstractClientPlayer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.*;

import static com.v2t.puellamagi.client.transformation.model.角色骨架.*;

/** 每套外观共用原始凸块，每位玩家独立保留各刀首次可见时的姿态。 */
final class 变身伤口 {
    private record 切口(破坏切面 刀,float 已恢复,boolean 新生) {}
    private static final class 记录 {
        final Map<破坏切面,Map<String,Matrix4f>> 姿态=new HashMap<>();
        List<切口> 切口表=List.of();
        Map<String,List<面>> 网格=Map.of();
    }

    private final Map<AbstractClientPlayer,记录> 玩家表=new WeakHashMap<>();
    private final Map<块,List<残缺多边形>> 原稿=new LinkedHashMap<>();
    private final Map<残缺多边形,面> 原面=new IdentityHashMap<>();

    Map<String,List<面>> 读取(角色骨架 model,AbstractClientPlayer player,Map<String,Matrix4f> matrices) {
        var data=残缺客户端缓存.获取(player.getId());
        if (data==null || data.是否为空()) {
            玩家表.remove(player);
            return Map.of();
        }
        var state=玩家表.computeIfAbsent(player,key->new 记录());
        var cuts=new ArrayList<切口>();
        for (var cut:data.获取所有切面()) {
            if (data.重构分界(cut.cutId())) {
                cuts.clear();
                cuts.add(new 切口(data.新生切面(cut),0,true));
            } else cuts.add(new 切口(cut,data.恢复比例(cut.cutId()),false));
        }
        if (state.切口表.equals(cuts)) return state.网格;
        if (原稿.isEmpty()) 烘焙(model);
        state.姿态.keySet().retainAll(data.获取所有切面());
        var mesh=new LinkedHashMap<>(原稿);
        for (var wound:cuts) {
            var cut=wound.刀;
            var poses=wound.新生 ? 命中姿态(model,null,cut,0)
                    : state.姿态.computeIfAbsent(cut,k->命中姿态(model,matrices,k,player.isCrouching()?2:0));
            骨架切割.切开(mesh,cut,poses,wound.已恢复);
        }
        var result=new HashMap<String,List<面>>();
        mesh.forEach((key,faces)->{
            var list=result.computeIfAbsent(key.骨名(),k->new ArrayList<>());
            var anchor=model.anchors.get(key.骨名());
            for (var face:faces) {
                var original=原面.get(face);
                if (original!=null) list.add(original);
                else for (var quad:face.转换为Quad列表()) {
                    var points=new 点[quad.length];
                    for (int i=0;i<points.length;i++) {
                        var v=quad[i];
                        points[i]=new 点(new Vector3f(v.x,v.y,v.z),v.u,v.v,anchor==null?0:anchor.权重(v.y));
                    }
                    list.add(new 面(points,face.法线,key.序号()));
                }
            }
        });
        state.切口表=cuts;
        return state.网格=result;
    }

    private void 烘焙(角色骨架 model) {
        for (var bone:model.bones) for (var face:bone.faces()) {
            var vertices=new ArrayList<残缺顶点>(4);
            for (var point:face.points()) {
                var v=point.pos();
                vertices.add(new 残缺顶点(v.x,v.y,v.z,point.u(),point.v()));
            }
            var polygon=new 残缺多边形(vertices,face.normal());
            原面.put(polygon,face);
            原稿.computeIfAbsent(new 块(bone.name(),face.cube()),k->new ArrayList<>()).add(polygon);
        }
    }

    /** 与变身渲染的局部坐标一致，去掉相机与实体平移。新生和零缩放的骨骼用静止姿态。 */
    private static Map<String,Matrix4f> 命中姿态(角色骨架 model,Map<String,Matrix4f> current,破坏切面 cut,float lift) {
        var root=new Matrix4f().rotateY((float)Math.toRadians(180-cut.存储偏航()))
                .scale(-UNIT,UNIT,UNIT).translate(0,lift,0);
        var rest=new Matrix4f(root).scale(model.scale());
        var poses=new HashMap<String,Matrix4f>();
        for (var bone:model.bones) {
            var matrix=current==null?null:current.get(bone.name());
            if (matrix!=null && matrix.isFinite() && matrix.determinant()!=0) {
                poses.put(bone.name(),new Matrix4f(root).mul(matrix));
            } else {
                var p=bone.pivot();
                var r=bone.rest();
                poses.put(bone.name(),new Matrix4f(poses.getOrDefault(bone.parent(),rest)).translate(p)
                        .rotateZYX((float)Math.toRadians(r.z),(float)Math.toRadians(r.y),(float)Math.toRadians(r.x))
                        .translate(-p.x,-p.y,-p.z));
            }
        }
        return poses;
    }
}
