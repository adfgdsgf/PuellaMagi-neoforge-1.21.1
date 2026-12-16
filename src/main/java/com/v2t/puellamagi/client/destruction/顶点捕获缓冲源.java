// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/顶点捕获缓冲源.java

package com.v2t.puellamagi.client.destruction;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 顶点捕获缓冲源——把"一次渲染实际画出了什么"原样录下来（客户端）
 *
 * 用途（残肢渲染的地基）：让来源生物的渲染器把掉落件照原样画一遍，但不画到屏幕上，
 * 而是画进本缓冲源。录下来的是【最终顶点】：位置已经过渲染器静态变换与部件姿态链，
 * 并且按 {@link RenderType} 分组——所以覆盖层（羊毛、衣服、盔甲、发光眼）各自的
 * 贴图与渲染状态全都在里面，一个都不会漏，也不需要本系统去猜任何一条渲染标准。
 *
 * 之后每帧只需把录下的顶点按刚体位姿重新提交给对应 RenderType（只搬不算），
 * 与"切一次只搬不切"同一条原则。
 *
 * 线程：客户端渲染线程内使用，实例不共享。
 */
public final class 顶点捕获缓冲源 implements MultiBufferSource {

    /**
     * 录下的一个顶点（渲染器输出空间；光照另行按当前帧覆盖，故不复用录下的 uv2）。
     */
    public record 捕获顶点(float x, float y, float z,
                          int color,
                          float u, float v,
                          int overlay,
                          float nx, float ny, float nz) {}

    /** 每种 RenderType 使用同一个消费者，以保持该类型下的顶点顺序。 */
    private final Map<RenderType, 记录消费者> 消费者表 = new LinkedHashMap<>();

    @Override
    public VertexConsumer getBuffer(RenderType 类型) {
        return 消费者表.computeIfAbsent(类型, k -> new 记录消费者());
    }

    /** 结束录制，提交各消费者尚未完成的最后一个顶点。 */
    public Map<RenderType, List<捕获顶点>> 取录像() {
        Map<RenderType, List<捕获顶点>> 录像 = new LinkedHashMap<>();
        消费者表.forEach((类型, 消费者) -> {
            消费者.提交当前顶点();
            if (!消费者.顶点表.isEmpty()) {
                录像.put(类型, 消费者.顶点表);
            }
        });
        return 录像;
    }

    /**
     * 逐属性提交时，新的 addVertex 结束前一个顶点。开闸状态在收到位置时记录，
     * 因此最后一个碎块顶点可以在 ModelPart 离开渲染上下文后安全收尾。
     */
    private static final class 记录消费者 implements VertexConsumer {
        private final List<捕获顶点> 顶点表 = new ArrayList<>();

        private boolean 当前顶点已授权;
        private float x, y, z;
        private int color = -1;
        private float u, v;
        private int overlay;
        private float nx, ny, nz = 1.0f;

        @Override
        public VertexConsumer addVertex(float px, float py, float pz) {
            提交当前顶点();
            当前顶点已授权 = 残肢渲染上下文.是否开闸();
            x = px;
            y = py;
            z = pz;
            return this;
        }

        @Override
        public VertexConsumer setColor(int pr, int pg, int pb, int pa) {
            return setColor(FastColor.ARGB32.color(pa, pr, pg, pb));
        }

        @Override
        public VertexConsumer setColor(int packedColor) {
            color = packedColor;
            return this;
        }

        @Override
        public VertexConsumer setUv(float pu, float pv) {
            u = pu;
            v = pv;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int pu, int pv) {
            overlay = (pv << 16) | (pu & 0xFFFF);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int pu, int pv) {
            // 光照在重放时从残肢的当前位置取得。
            return this;
        }

        @Override
        public VertexConsumer setNormal(float pnx, float pny, float pnz) {
            nx = pnx;
            ny = pny;
            nz = pnz;
            return this;
        }

        private void 提交当前顶点() {
            if (当前顶点已授权) {
                顶点表.add(new 捕获顶点(x, y, z, color, u, v, overlay, nx, ny, nz));
            }
            当前顶点已授权 = false;
            color = -1;
            u = v = 0.0f;
            overlay = 0;
            nx = ny = 0.0f;
            nz = 1.0f;
        }
    }
}
