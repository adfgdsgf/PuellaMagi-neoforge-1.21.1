package com.v2t.puellamagi.client.transformation;

import java.util.*;
import static com.v2t.puellamagi.client.transformation.角色骨架.*;

/** 同级的头与长发分别提供头部姿态和发尾姿态。权重只由静止位置决定，共边顶点保持连续。 */
final class 发束绑定 {
    private 发束绑定() {}

    static List<骨> 烘焙(List<骨> bones) {
        骨 head=null, hair=null;
        for (var bone:bones) {
            if (bone.name().equals("Head")) head=bone;
            if (bone.name().equals("LongHair")) hair=bone;
        }
        // 已继承头部姿态的骨架沿用模型自身的层级。
        if (head==null || hair==null || !Objects.equals(head.parent(),hair.parent())) return List.copyOf(bones);
        float neck=head.pivot().y;
        float length=hair.pivot().distance(head.pivot())*2;
        if (!(length>0)) return List.copyOf(bones);
        var strands=new HashSet<String>();
        var bound=new ArrayList<骨>(bones.size());
        for (var bone:bones) {
            if (bone!=hair && !strands.contains(bone.parent())) {
                bound.add(bone);
                continue;
            }
            strands.add(bone.name());
            var faces=new ArrayList<面>(bone.faces().size());
            for (var face:bone.faces()) {
                var points=face.points().clone();
                for (int i=0;i<points.length;i++) {
                    var point=points[i];
                    float t=Math.clamp(1+(point.pos().y-neck)/length,0f,1f);
                    if (t>0) points[i]=new 点(point.pos(),point.u(),point.v(),t*t*(3-2*t));
                }
                faces.add(new 面(points,face.normal()));
            }
            bound.add(new 骨(bone.name(),bone.parent(),bone.pivot(),bone.rest(),faces));
        }
        return List.copyOf(bound);
    }
}
