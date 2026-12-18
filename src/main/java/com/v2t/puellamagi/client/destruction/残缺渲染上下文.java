// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残缺渲染上下文.java

package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.api.destruction.残缺数据;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import java.util.List;

/** 模型由同类实体共用，等本实体的 setupAnim 结束才读取姿态、切割和发布保留网格。 */
public final class 残缺渲染上下文 {
    private 残缺渲染上下文() {}

    private record Frame(LivingEntity entity, float partial, Matrix4f inverse,
                         模型部件映射器.映射结果 mapping, 残缺数据 data, Frame outer, 几何捕获器 capture) {}

    private static final ThreadLocal<Frame> 当前 = new ThreadLocal<>();

    public static void 进入(LivingEntity entity, LivingEntityRenderer<?, ?> renderer,
                          Matrix4f base, float partial) {
        var outer = 当前.get();
        boolean live = entity != null && !残肢渲染上下文.是否残肢模式();
        var data = live ? 残缺客户端缓存.获取(entity.getId()) : null;
        boolean inspect = live && 破坏诊断.是否开启() && 身体地图.获取(entity.getId()) == null;
        boolean damaged = data != null && !data.是否为空();
        if (!inspect && !damaged && outer == null) return;
        var mapping = inspect || damaged ? 模型部件映射器.获取渲染器映射(renderer) : null;
        当前.set(new Frame(entity, partial, base == null ? null : new Matrix4f(base).invert(),
                mapping, damaged ? data : null, outer, null));
    }

    public static void 记录模型矩阵(PoseStack stack) {
        Frame frame = 当前.get();
        if (frame == null || frame.mapping == null || frame.inverse == null) return;
        var entity = frame.entity;
        if (entity.deathTime > 0 || entity.isAutoSpinAttack()) return;
        float yaw = net.minecraft.util.Mth.rotLerp(frame.partial, entity.yBodyRotO, entity.yBodyRot);
        Matrix4f local = new Matrix4f().rotateY((float)Math.toRadians(yaw - 180.0))
                .mul(frame.inverse).mul(stack.last().pose());
        if (!local.isFinite() || local.determinant() == 0) return;
        int id = entity.getId();
        var mapping = frame.mapping;
        if (frame.data == null) {
            身体地图.构建(id, mapping.顶级部件(), mapping.名字映射(), local);
            return;
        }
        if (残缺网格缓存.是否脏(id)) 身体地图.构建(id,mapping.顶级部件(),mapping.名字映射(),local);
        if (残缺网格缓存.有网格(id)) {
            NeoForge.EVENT_BUS.post(new 残缺姿态事件(entity,frame.partial,mapping,local,stack));
        }
        var capture=几何捕获器.开始(id,frame.data.获取所有切面());
        当前.set(new Frame(entity,frame.partial,frame.inverse,mapping,frame.data,frame.outer,capture));
    }

    public static void 记录部件(ModelPart part,Matrix4f pose) {
        Frame frame=当前.get();
        if (frame!=null && frame.capture!=null)
            frame.capture.读取(part,frame.mapping,frame.inverse,pose);
    }

    public static void 离开() {
        Frame frame = 当前.get();
        if (frame == null || frame.outer == null) 当前.remove();
        else 当前.set(frame.outer);
        if (frame!=null && frame.capture!=null) frame.capture.完成();
    }

    public static void 清除全部() {
        当前.remove();
    }

    public static boolean 是否接管中() {
        Frame frame = 当前.get();
        return frame != null && frame.data != null;
    }

    public static List<残缺多边形> 查定型网格(ModelPart part) {
        Frame frame = 当前.get();
        if (frame == null || frame.data == null) return null;
        String key = frame.mapping.名字映射().get(part);
        return key == null ? null : 残缺网格缓存.获取部件网格(frame.entity.getId(), key);
    }
}
