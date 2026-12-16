// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残缺渲染上下文.java

package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.destruction.残缺数据;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;

import java.util.IdentityHashMap;
import java.util.List;

/**
 * 残缺渲染上下文——把"当前正在渲染哪个实体"传给 ModelPart.compile 的线程级桥（客户端，步骤4）
 *
 * 为什么需要它（步骤4三大难点之一：compile 不知道"我是谁"）：
 * - {@code ModelPart.compile} 只认得自己这个部件实例，拿不到 entityId、拿不到名字。
 * - 而且【同种生物的所有实例共享同一批 ModelPart 对象】（所有僵尸用同一个 ZombieModel），
 *   靠部件实例根本区分不了"僵尸A被切了头、僵尸B完好"。
 * - 解法：实体渲染器在 render() 的 HEAD（确知实体）把"当前实体 + 该模型的名字映射"
 *   压进本 ThreadLocal 上下文；compile 时回查上下文，才知道"我属于哪个实体、我叫什么名"。
 *   render() 的 RETURN 弹出上下文，恢复嵌套渲染（如骑乘）的外层环境。
 *
 * 「只切一次」的触发点也在这里：
 * - 进入实体渲染时（{@link #进入}），若该实体被标脏，立刻调几何捕获器切一次、写定型网格、清脏。
 *   之后本帧及后续帧的 compile 全是纯搬（直到下次切面变化再标脏）。
 * - 部件动画姿态不进切割计算（只用 initialPose 链），攻击/走路动画不影响切口稳定性。
 *
 * 线程：渲染全程单线程（客户端主渲染线程），用普通字段栈足够；仍按 ThreadLocal 写以防御
 * 第三方异步渲染。
 */
public final class 残缺渲染上下文 {
    private 残缺渲染上下文() {}

    /**
     * 一帧内"当前实体"的渲染上下文快照。
     *
     * @param entityId   当前实体网络ID
     * @param 名字映射   该模型的"部件实例 → 全局唯一名"映射（与几何捕获器存网格共用）
     * @param 实体       当前实体（取身体偏航插值、判断死亡/回旋姿态）
     * @param 部分tick   渲染插值系数（与渲染器取身体偏航同一口径）
     * @param 基准A0     render HEAD 时刻的 PoseStack 矩阵（= 相机 ∘ 实体平移，剥渲染器变换的基准）
     * @param 是否有数据 该实体是否持有残缺数据（compile 快速短路：false 直接走原版）
     */
    private record 帧上下文(int entityId,
                           IdentityHashMap<ModelPart, String> 名字映射,
                           LivingEntity 实体,
                           float 部分tick,
                           Matrix4f 基准A0,
                           boolean 是否有数据) {}

    /** 当前线程的渲染上下文（嵌套渲染时为最近一层；null 表示当前不在受控实体渲染中）。 */
    private static final ThreadLocal<帧上下文> 当前 = new ThreadLocal<>();

    /** entityId → 渲染器静态变换 X（上一帧捕获缓存；切割只用它，缺失时推迟切割）。 */
    private static final java.util.Map<Integer, Matrix4f> 渲染器静态变换缓存 = new java.util.concurrent.ConcurrentHashMap<>();

    /** 已报告过"等待捕获"的实体（每个实体只报一次，避免刷屏）。 */
    private static final java.util.Set<Integer> 已报告等待捕获 = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * 进入某实体的渲染（实体渲染器 render HEAD 调用）。
     *
     * 这里完成「脏则切一次」：若该实体标脏，调几何捕获器对主模型+层模型的全部顶级部件
     * 切一次、写定型网格、清脏。然后建立本帧上下文供 compile 回查。
     *
     * @param 实体   正在渲染的实体
     * @param 渲染器 该实体的活体渲染器（模型枚举的唯一入口，含羊毛/衣服等叠加层模型）
     */
    public static void 进入(LivingEntity 实体,
                           net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> 渲染器,
                           Matrix4f 基准A0, float 部分tick) {
        if (实体 == null) {
            当前.set(null);
            return;
        }
        // 残肢模式让路：那是"把掉落件当模型画一遍"，假实体不该被当成受伤的活体去切。
        if (残肢渲染上下文.是否残肢模式()) {
            当前.set(null);
            return;
        }
        // 诊断开启时，未受伤的生物也构建身体地图 —— 先看清系统眼里的身体，再决定砍哪。
        // 只在诊断开着时做：常规游戏零开销。
        if (破坏诊断.是否开启() && 身体地图.获取(实体.getId()) == null) {
            Matrix4f X诊断 = 渲染器静态变换缓存.get(实体.getId());
            if (X诊断 != null) {
                模型部件映射器.映射结果 映射诊断 = 模型部件映射器.获取渲染器映射(渲染器);
                身体地图.构建(实体.getId(), 映射诊断.顶级部件(), 映射诊断.名字映射(), X诊断);
            }
        }

        // 取该实体当前残缺数据（客户端镜像）。无破坏 → 不接管，compile 走原版。
        残缺数据 数据 = 残缺客户端缓存.获取(实体.getId());
        boolean 有数据 = 数据 != null && !数据.是否为空();
        IdentityHashMap<ModelPart, String> 名字映射 = new IdentityHashMap<>();
        模型部件映射器.映射结果 映射 = null;
        if (有数据) {
            // 参与渲染的模型（主模型 + 各层自己的模型）由映射器按渲染器统一决定——
            // 与残肢渲染路径共用同一份映射，杜绝"一边带层、一边不带层"的分裂。
            映射 = 模型部件映射器.获取渲染器映射(渲染器);
            名字映射 = 映射.名字映射();
        }

        // 「只切一次」：标脏时切一次、写网格、清脏；非脏直接复用已有定型网格。
        if (有数据 && 映射 != null && 残缺网格缓存.是否脏(实体.getId())) {
            // 渲染器静态变换 X【只用渲染链捕获的真实矩阵】（任意 mod 渲染器自动正确）。
            // 绝不静默回退硬编码：捕获尚未完成时推迟切割（保持脏标记，下一帧再试），
            // 并记录日志——捕获是否生效对测试完全可见。
            Matrix4f X = 渲染器静态变换缓存.get(实体.getId());
            if (X == null) {
                if (!已报告等待捕获.contains(实体.getId())) {
                    已报告等待捕获.add(实体.getId());
                    PuellaMagi.LOGGER.info("[捕获诊断] entityId={} 等待渲染器矩阵捕获（切割推迟，不使用硬编码回退）",
                            实体.getId());
                }
                当前.set(new 帧上下文(实体.getId(), 名字映射, 实体, 部分tick,
                        基准A0 != null ? new Matrix4f(基准A0) : null, 有数据));
                return; // 推迟：保持脏标记，捕获成功后下一帧再切。
            }
            try {
                几何捕获器.捕获(实体.getId(),
                        映射.顶级部件(),
                        名字映射,
                        数据.获取所有切面(),
                        X);
            } catch (Throwable e) {
                PuellaMagi.LOGGER.error("[残缺渲染上下文] 几何捕获异常 entityId={}", 实体.getId(), e);
            } finally {
                // 无论成败都清脏：避免异常实体每帧重切刷日志（失败=本帧起走原版，不影响其他实体）。
                残缺网格缓存.清脏(实体.getId());
            }
        }

        当前.set(new 帧上下文(实体.getId(), 名字映射, 实体, 部分tick,
                基准A0 != null ? new Matrix4f(基准A0) : null, 有数据));
    }

    /**
     * renderToBuffer 入口调用（Mixin 转发）：用本帧的 B 与 render HEAD 的 A0 相减，
     * 得到渲染器真实静态变换 X 并缓存，供下一次切割使用。
     *
     * 数学：B = A0 · R_y(180°−yaw) · X ⟹ X = R_y(yaw−180°) · A0⁻¹ · B
     * （yaw 取 yBodyRot 的渲染插值，与渲染器同一口径；相机/实体平移在 A0 里，相减即消）。
     * 死亡/回旋姿态会往链里塞动画矩阵 → 这些姿态下不更新缓存（保持上一份干净 X）。
     *
     * @param 模型矩阵 renderToBuffer 时刻的 PoseStack 顶层矩阵
     */
    public static void 记录模型矩阵(Matrix4f 模型矩阵) {
        帧上下文 ctx = 当前.get();
        if (ctx == null || !ctx.是否有数据) {
            return;
        }
        LivingEntity 实体 = ctx.实体;
        if (实体.deathTime > 0 || 实体.isAutoSpinAttack()) {
            return;
        }
        if (ctx.基准A0 == null) {
            return;
        }
        // 与渲染器同口径的身体偏航插值（Mth.rotLerp(partialTick, yBodyRotO, yBodyRot)）。
        float yaw = net.minecraft.util.Mth.rotLerp(ctx.部分tick, 实体.yBodyRotO, 实体.yBodyRot);
        Matrix4f X = new Matrix4f()
                .rotateY((float) Math.toRadians(yaw - 180.0))
                .mul(new Matrix4f(ctx.基准A0).invert())
                .mul(模型矩阵);
        渲染器静态变换缓存.put(ctx.entityId, X);
        已报告等待捕获.remove(ctx.entityId);
        // 注：捕获成功不逐帧记日志（历史教训：每帧日志刷屏 + I/O 拖帧）。
    }

    /**
     * 离开某实体的渲染（实体渲染器 render RETURN 调用），清空上下文。
     */
    public static void 离开() {
        当前.remove();
    }

    /** 清除某实体的渲染器静态变换缓存（实体移除/破坏恢复时调用）。 */
    public static void 清除静态变换缓存(int entityId) {
        渲染器静态变换缓存.remove(entityId);
        已报告等待捕获.remove(entityId);
    }

    /** 清除全部（客户端断开连接时调用）。 */
    public static void 清除全部() {
        渲染器静态变换缓存.clear();
        已报告等待捕获.clear();
    }

    // ==================== 供 compile Mixin 回查 ====================

    /**
     * 当前是否处于"持有残缺数据"的实体渲染中（compile 快速短路用）。
     * false → compile 不介入，原版照常绘制（绝大多数实体走这条，零开销）。
     */
    public static boolean 是否接管中() {
        帧上下文 ctx = 当前.get();
        return ctx != null && ctx.是否有数据;
    }

    /**
     * 反查某部件在当前实体下的定型网格（compile 命中时调用）。
     *
     * @param 部件 正在 compile 的部件实例
     * @return 该部件的定型多边形列表；本部件未被接管（无网格）时返回 null → compile 走原版
     */
    public static List<残缺多边形> 查定型网格(ModelPart 部件) {
        帧上下文 ctx = 当前.get();
        if (ctx == null || !ctx.是否有数据) {
            return null;
        }
        String 部件名 = ctx.名字映射.get(部件);
        if (部件名 == null) {
            return null; // 该部件不在名字映射里（理论不应发生）→ 走原版。
        }
        return 残缺网格缓存.获取部件网格(ctx.entityId, 部件名);
    }
}
