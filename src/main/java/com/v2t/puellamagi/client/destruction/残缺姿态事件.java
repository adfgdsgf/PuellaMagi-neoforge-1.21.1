package com.v2t.puellamagi.client.destruction;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import org.joml.Matrix4f;

/** 活体模型已完成动画与切割。只允许在当前渲染栈内叠加实体局部变换。 */
public final class 残缺姿态事件 extends Event {
    public final LivingEntity 实体;
    public final float 插值;
    public final 模型部件映射器.映射结果 映射;
    public final Matrix4f 局部矩阵;
    private final PoseStack 栈;
    private boolean 需要物理;
    public void 启用物理() { 需要物理=true; }
    boolean 需要物理() { return 需要物理; }

    残缺姿态事件(LivingEntity entity, float partial, 模型部件映射器.映射结果 mapping,
             Matrix4f local, PoseStack stack) {
        实体 = entity;
        插值 = partial;
        映射 = mapping;
        局部矩阵 = local;
        栈 = stack;
    }

    public void 应用(Matrix4f transform) {
        栈.mulPose(new Matrix4f(局部矩阵).invert().mul(transform).mul(局部矩阵));
    }
}
