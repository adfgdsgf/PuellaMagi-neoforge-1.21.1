package com.v2t.puellamagi.client.destruction;

import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import java.util.*;

/** 中立姿态用于判断模型的结构连接。动画姿态只用于新伤的实际刀口和离体位置。 */
final class 模型骨架 {
    private final Map<String,Matrix4f> 骨架=new LinkedHashMap<>();
    private final Set<ModelPart> 已读=Collections.newSetFromMap(new IdentityHashMap<>());

    模型骨架(模型部件映射器.映射结果 mapping) {
        for (var root:mapping.顶级部件()) 递归(root,new Matrix4f(),mapping);
    }

    private void 递归(ModelPart part,Matrix4f parent,模型部件映射器.映射结果 mapping) {
        if (!已读.add(part)) return;
        var local=new Matrix4f(parent);
        部件空间换算器.应用initialPose(local,part.getInitialPose());
        骨架.put(mapping.名字映射().get(part),local);
        for (var child:模型部件读取器.读取子部件(part).values()) 递归(child,local,mapping);
    }

    Map<String,Matrix4f> 参考姿态() { return 骨架; }

    static Matrix4f 命中姿态(float yaw,float hitYaw,Matrix4f actual) {
        return new Matrix4f().rotateY((float)Math.toRadians(yaw-hitYaw)).mul(actual);
    }

    Matrix4f 复原(String name,float hitYaw,Matrix4f local) {
        return new Matrix4f().rotateY((float)Math.toRadians(180-hitYaw)).mul(local).mul(骨架.get(name));
    }
}
