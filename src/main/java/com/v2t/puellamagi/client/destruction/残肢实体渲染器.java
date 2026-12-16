// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残肢实体渲染器.java

package com.v2t.puellamagi.client.destruction;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.system.destruction.残肢实体;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 残肢实体渲染器——把掉落件画成"死"的刚体（阶段3）
 *
 * 核心做法（不自己重写渲染标准）：
 * 让【来源生物自己的渲染器】把这块残肢照原样画一遍，画进 {@link 顶点捕获缓冲源} 录下来，
 * 之后每帧只把录像按刚体位姿重新提交（只搬不算）。
 *
 * 为什么必须这样，而不是自己遍历模型树画：
 * - 覆盖层（羊毛、村民衣服、盔甲、发光眼）各有自己的模型与贴图，
 *   手写遍历只会画到主模型，覆盖层整片丢失。
 * - RenderType 也不该由本系统猜：原版活体用的是 {@code entityCutoutNoCull}（不剔除背面），
 *   猜成 {@code entityCutout} 就会"转个视角某些面就不见了"。让原版自己挑，永远对。
 *
 * 录像内容 = {@link RenderType} → 最终顶点（位置已含渲染器静态变换与部件姿态链）。
 * 只录一次，缓存在弱引用表里（实体被客户端移除后条目自动消失，无需手工清理）。
 *
 * 摆放：录像里的顶点处于"渲染空间"（Y 向上、原点=来源生物脚底），
 * 故先量出录像的包围盒，再平移让"底面中心"落在实体位置上 —— 不含任何高度魔数，
 * 实体落地 = 残肢贴地。整体套上刚体朝向（yRot 渲染插值）。
 *
 * 注意：{@code EntityRenderer} 收到的 PoseStack 已由调度器定位到实体插值位置，
 * 这里绝不能再 translate 实体坐标。
 */
public class 残肢实体渲染器 extends EntityRenderer<残肢实体> {

    /** 一块残肢的录像 + 它在渲染空间的包围盒。 */
    private record 录像项(Map<RenderType, List<顶点捕获缓冲源.捕获顶点>> 录像, float[] 盒) {}

    /**
     * 残肢实体 → 录像（弱引用键）。
     * 客户端把该实体移除后，条目随之被回收——生命周期跟着实体走，不需要额外清理挂钩。
     */
    private static final Map<残肢实体, 录像项> 录像表 = new WeakHashMap<>();

    /** 已报告过"录不到几何"的实体（每实体一次，避免刷屏）。 */
    private static final java.util.Set<Integer> 已报告无几何 = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 假实体缓存（按来源类型）：调用来源渲染器需要一个实体实例，避免每次新建。 */
    private static final Map<EntityType<?>, LivingEntity> 假实体缓存 = new java.util.concurrent.ConcurrentHashMap<>();

    public 残肢实体渲染器(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(残肢实体 残肢, float entityYaw, float partialTick,
                       PoseStack stack, MultiBufferSource buffer, int packedLight) {
        录像项 项 = 录像表.get(残肢);
        if (项 == null) {
            项 = 录制(残肢, partialTick);
            if (项 == null) {
                return; // 本帧还录不出来（碎块缓存缺失等），下一帧再试。
            }
            录像表.put(残肢, 项);
        }

        stack.pushPose();
        // 刚体朝向（先旋转、后对齐平移：平移在模型自身坐标里做，故残肢绕自己的竖轴自旋）。
        float yaw = net.minecraft.util.Mth.rotLerp(partialTick, 残肢.yRotO, 残肢.getYRot());
        stack.mulPose(Axis.YP.rotationDegrees(yaw));
        stack.translate(-(项.盒[3] + 项.盒[0]) / 2.0f, -项.盒[1], -(项.盒[5] + 项.盒[2]) / 2.0f);

        Matrix4f 位置矩阵 = stack.last().pose();
        Matrix3f 法线矩阵 = stack.last().normal();
        for (Map.Entry<RenderType, List<顶点捕获缓冲源.捕获顶点>> 组 : 项.录像.entrySet()) {
            VertexConsumer consumer = buffer.getBuffer(组.getKey());
            for (顶点捕获缓冲源.捕获顶点 顶 : 组.getValue()) {
                Vector4f p = 位置矩阵.transform(new Vector4f(顶.x(), 顶.y(), 顶.z(), 1.0f));
                Vector3f n = 法线矩阵.transform(new Vector3f(顶.nx(), 顶.ny(), 顶.nz()));
                consumer.addVertex(p.x, p.y, p.z,
                        顶.color(),
                        顶.u(), 顶.v(),
                        顶.overlay(), packedLight,
                        n.x, n.y, n.z);
            }
        }
        stack.popPose();

        super.render(残肢, entityYaw, partialTick, stack, buffer, packedLight);
    }

    /**
     * 录一次：让来源渲染器把这块残肢画进捕获缓冲源。
     *
     * @return 录像项；碎块几何缺失或来源渲染器不可用时返回 null
     */
    private static 录像项 录制(残肢实体 残肢, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return null;
        }
        Map<String, List<残缺多边形>> 碎块 = 取本件碎块(残肢);
        if (碎块.isEmpty()) {
            if (已报告无几何.add(残肢.getId())) {
                PuellaMagi.LOGGER.info(
                        "[残肢渲染] 无碎块几何，跳过绘制 id={} 来源实体={} cutId={} 部件={}",
                        残肢.getId(), 残肢.获取来源实体ID(), 残肢.获取cutId(), 残肢.获取部件名s());
            }
            return null;
        }

        // 绘制替身【首选被切的那只本体】。
        //
        // 为什么不能用 EntityType.create 造一个新实例（黑羊掉出白肉的根因）：
        // 外观有大量信息存在 SynchedEntityData 上——羊毛色、猫/狼/马的品种、村民职业与服饰、
        // 热带鱼花纹、羊驼颜色、狐狸雪狐变种、蘑菇牛。新造的实例全是默认值，
        // 于是黑羊的残肢画成白色。用本体则这些同步数据、渲染层、贴图全是对的。
        //
        // 本体已死/离开视野时才退回按类型造的替身——那是"来源已消失"的降级，不是常规路径。
        EntityType<?> 来源类型 = 残肢.获取来源类型();
        LivingEntity 替身 = null;
        Entity 本体 = mc.level.getEntity(残肢.获取来源实体ID());
        if (本体 instanceof LivingEntity 活体本体 && 活体本体.getType() == 来源类型) {
            替身 = 活体本体;
        }
        if (替身 == null) {
            替身 = 假实体缓存.computeIfAbsent(来源类型, 类型 -> {
                Entity e = 类型.create(mc.level);
                return (e instanceof LivingEntity 活体) ? 活体 : null;
            });
        }
        if (替身 == null) {
            return null;
        }
        final LivingEntity 绘制替身 = 替身;
        if (!(mc.getEntityRenderDispatcher().getRenderer(绘制替身) instanceof LivingEntityRenderer<?, ?> 活体渲染器)) {
            return null;
        }

        模型部件映射器.映射结果 映射 = 模型部件映射器.获取渲染器映射(活体渲染器);
        顶点捕获缓冲源 捕获源 = new 顶点捕获缓冲源();
        残肢渲染上下文.进入(映射.名字映射(), 碎块);
        try {
            @SuppressWarnings({"rawtypes", "unchecked"})
            LivingEntityRenderer raw渲染器 = (LivingEntityRenderer) 活体渲染器;
            raw渲染器.render(绘制替身, 0.0f, partialTick, new PoseStack(), 捕获源, 0);
        } catch (Throwable e) {
            PuellaMagi.LOGGER.error("[残肢渲染] 来源渲染器绘制失败 来源={}",
                    来源类型.getDescriptionId(), e);
            return null;
        } finally {
            残肢渲染上下文.离开();
        }

        Map<RenderType, List<顶点捕获缓冲源.捕获顶点>> 录像 = 捕获源.取录像();
        if (录像.isEmpty()) {
            if (已报告无几何.add(残肢.getId())) {
                PuellaMagi.LOGGER.info("[残肢渲染] 来源渲染器未画出任何顶点 id={} 部件={}",
                        残肢.getId(), 残肢.获取部件名s());
            }
            return null;
        }
        return new 录像项(录像, 算包围盒(录像));
    }

    /** 本残肢应画的碎块 = 它的部件名单 ∩ 该次切割的碎块缓存。 */
    private static Map<String, List<残缺多边形>> 取本件碎块(残肢实体 残肢) {
        Map<String, List<残缺多边形>> 结果 = new HashMap<>();
        Map<String, List<残缺多边形>> 全部 = 残肢碎块缓存.获取(残肢.获取来源实体ID(), 残肢.获取cutId());
        if (全部 == null) {
            return 结果;
        }
        for (String 名 : 残肢.获取部件名s()) {
            List<残缺多边形> 网格 = 全部.get(名);
            if (网格 != null && !网格.isEmpty()) {
                结果.put(名, 网格);
            }
        }
        return 结果;
    }

    /** 录像顶点的轴对齐包围盒 [minX,minY,minZ,maxX,maxY,maxZ]（渲染空间）。 */
    private static float[] 算包围盒(Map<RenderType, List<顶点捕获缓冲源.捕获顶点>> 录像) {
        float[] 盒 = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        for (List<顶点捕获缓冲源.捕获顶点> 组 : 录像.values()) {
            for (顶点捕获缓冲源.捕获顶点 顶 : 组) {
                盒[0] = Math.min(盒[0], 顶.x());
                盒[1] = Math.min(盒[1], 顶.y());
                盒[2] = Math.min(盒[2], 顶.z());
                盒[3] = Math.max(盒[3], 顶.x());
                盒[4] = Math.max(盒[4], 顶.y());
                盒[5] = Math.max(盒[5], 顶.z());
            }
        }
        return 盒;
    }

    @Override
    public ResourceLocation getTextureLocation(残肢实体 entity) {
        // 贴图由录像里的 RenderType 各自携带（覆盖层各用各的），本方法不参与绘制。
        return ResourceLocation.parse("missingno");
    }
}
