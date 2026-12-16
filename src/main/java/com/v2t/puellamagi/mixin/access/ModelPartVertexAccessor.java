// 文件路径: src/main/java/com/v2t/puellamagi/mixin/access/ModelPartVertexAccessor.java

package com.v2t.puellamagi.mixin.access;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * ModelPart.Vertex 内部字段访问器（Accessor Mixin）
 *
 * 职责：开放包私有类 {@code ModelPart.Vertex} 的 pos / u / v 字段。
 *
 * 与 {@link ModelPartPolygonAccessor} 同理，Vertex 是【包私有类】编译期不可引用，
 * 故用 {@code @Mixin(targets = "...")} 字符串内部名定位。Mixin 运行时给 Vertex 注入本接口，
 * 读取器拿到顶点实例（Object）后强转为本接口读取（pos 类型 org.joml.Vector3f 为 public，可引用）。
 */
@Mixin(targets = "net.minecraft.client.model.geom.ModelPart$Vertex")
public interface ModelPartVertexAccessor {

    /** 顶点位置（像素单位，部件本地空间）。 */
    @Accessor("pos")
    Vector3f puella$getPos();

    /** 顶点 U 贴图坐标。 */
    @Accessor("u")
    float puella$getU();

    /** 顶点 V 贴图坐标。 */
    @Accessor("v")
    float puella$getV();
}
