package com.v2t.puellamagi.client.transformation.model;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;

/** 逐骨骼提供材质参数。复用原有姿态、衣料和伤口裁面，着色器按模型原始坐标取纹。 */
public interface 随身光层 {
    VertexConsumer 顶点(MultiBufferSource buffers,ResourceLocation texture);
    int 色值(String 骨名);
    int 相位();
    int 底色值();
}
