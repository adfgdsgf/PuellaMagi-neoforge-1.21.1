// 文件路径: src/main/java/com/v2t/puellamagi/mixin/access/ModelPartAccessor.java

package com.v2t.puellamagi.mixin.access;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;
import java.util.Map;

/**
 * ModelPart 内部字段访问器（Accessor Mixin）
 *
 * 职责：把 {@link ModelPart} 的两个 private 字段开放给通用肢体破坏系统的几何捕获器读取，
 * 替代旧系统散落各处的反射代码（高内聚：所有对 MC 内部字段的访问集中在 access 包）。
 *
 * - cubes：本部件自身的方块体列表（每个 Cube 持有若干面 Polygon → Vertex）。
 * - children：本部件的子部件映射（部件名 → 子 ModelPart），几何捕获器据此递归遍历整棵模型树。
 *
 * 纯接口、零业务逻辑：只暴露字段，不改变任何渲染行为。
 */
@Mixin(ModelPart.class)
public interface ModelPartAccessor {

    /** 本部件自身的方块体列表（不含子部件）。 */
    @Accessor("cubes")
    List<ModelPart.Cube> puella$getCubes();

    /** 本部件的子部件映射（部件名 → 子部件）。 */
    @Accessor("children")
    Map<String, ModelPart> puella$getChildren();

    // —— 当前动画姿态字段（setupAnim 每帧写入；初始值来自 initialPose）——
    // 用途：切割时用「当前姿态链」换算切面，伤口焊到刀真实碰到的材质位置
    //（用 initialPose 会把伤口焊到静止姿态对应位置，目标动作越大偏差越大）。

    @Accessor("x")
    float puella$getX();

    @Accessor("y")
    float puella$getY();

    @Accessor("z")
    float puella$getZ();

    @Accessor("xRot")
    float puella$getXRot();

    @Accessor("yRot")
    float puella$getYRot();

    @Accessor("zRot")
    float puella$getZRot();
}
