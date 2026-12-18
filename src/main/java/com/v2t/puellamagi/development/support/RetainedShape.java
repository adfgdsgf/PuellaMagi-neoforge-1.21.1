package com.v2t.puellamagi.development.support;

import com.v2t.puellamagi.client.destruction.*;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.*;

/** Cache local mesh data only. Shared ModelPart transforms are sampled after setupAnim. */
final class RetainedShape {
    private record Solid(List<Vector3f> corners, Vector3f center, float volume) {
        static Solid from(List<残缺多边形> faces) {
            var loops=残缺多边形.面环(faces);
            var measure=com.v2t.puellamagi.foundation.geometry.体积矩.计算(loops);
            if (!(measure.体积()>0)) return null;
            var points=loops.stream().flatMap(List::stream).distinct().map(v -> v.toVector3f()).toList();
            return new Solid(points,measure.形心().toVector3f(),(float)measure.体积());
        }
    }

    private record Node(ModelPart part, Node parent, Solid mesh, Matrix4f transform) {}
    private final List<Node> nodes=new ArrayList<>();
    private final Set<ModelPart> seen=Collections.newSetFromMap(new IdentityHashMap<>());

    RetainedShape(残缺姿态事件 event) {
        for (ModelPart root:event.映射.主体根()) collect(root,null);
    }

    private void collect(ModelPart part,Node parent) {
        if (!seen.add(part)) return;
        var mesh=残缺渲染上下文.查定型网格(part);
        var node=new Node(part,parent,Solid.from(mesh!=null ? mesh : 模型部件读取器.读取自身多边形(part)),new Matrix4f());
        nodes.add(node);
        for (var child:模型部件读取器.读取子部件(part).values()) collect(child,node);
    }

    GroundPose.Shape sample(Matrix4f local) {
        var vertices=new ArrayList<Vector3f>();
        var center=new Vector3f();
        float mass=0;
        for (var node:nodes) {
            var part=node.part;
            var pose=node.transform.set(node.parent==null ? local : node.parent.transform);
            部件空间换算器.应用当前姿态(pose,part);
            pose.scale(part.xScale,part.yScale,part.zScale);
            var mesh=node.mesh;
            if (mesh==null || !part.visible || part.skipDraw) continue;
            float volume=mesh.volume*Math.abs(pose.determinant3x3());
            if (!(volume>0)) continue;
            mass+=volume;
            center.fma(volume,pose.transformPosition(mesh.center,new Vector3f()));
            for(var p:mesh.corners) vertices.add(pose.transformPosition(p,new Vector3f()));
        }
        if (!(mass>0) || !center.isFinite()) return null;
        center.div(mass);
        float sum=0;
        for (var p:vertices) sum+=p.distanceSquared(center);
        float inertia=sum/vertices.size();
        return inertia>0 && Float.isFinite(inertia) ? new GroundPose.Shape(vertices,center,inertia) : null;
    }
}
