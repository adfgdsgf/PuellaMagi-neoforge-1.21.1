package com.v2t.puellamagi.foundation.client.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;

/** 使用当前渲染状态提交即时顶点批次。 */
public final class 即时网格 {
    private 即时网格() {}

    public static void 绘制(BufferBuilder 缓冲区) {
        MeshData 网格 = 缓冲区.build();
        if (网格 != null) {
            BufferUploader.drawWithShader(网格);
        }
    }
}
