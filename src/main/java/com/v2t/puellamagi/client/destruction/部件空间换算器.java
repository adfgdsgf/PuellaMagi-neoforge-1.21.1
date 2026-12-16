// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/部件空间换算器.java

package com.v2t.puellamagi.client.destruction;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * 部件空间换算器——破坏切面（实体本地空间） ↔ 部件本地空间（客户端）
 *
 * 这是整套重建里最需要精确的一环：
 * 破坏切面存在「实体本地空间」（原点=实体脚底，坐标轴随命中瞬间的 bodyYaw 旋转——见 破坏切面.存储偏航），
 * 而模型部件顶点存在「部件本地空间」（经渲染器静态变换 + 各级 initialPose 后才落到世界）。
 *
 * 核心思想（杜绝视角污染的关键，以及兼容任意 mod 渲染器的关键）：
 * - 部件姿态链用【当前动画姿态】（setupAnim 每帧写入；初始值 = initialPose）累积——
 *   伤口焊到刀真实碰到的材质位置；网格仍存部件本地空间，之后每帧由 MC 套新姿态，
 *   只搬不切原则不变。绝不碰摄像机矩阵——这是"切一次永不飘"的根本。
 * - 渲染器的静态变换不再硬编码猜测，而是由 {@link 残缺渲染上下文} 在渲染链上【捕获真实矩阵】
 *   后传入（render HEAD 的 A0 与 renderToBuffer 调用点的 B 相减即得），任何 mod 渲染器自动正确。
 * - 切面按自身 {@code 存储偏航} 旋入部件空间：切面焊死在"命中那一刻的身体朝向"上，
 *   之后目标转身不影响已存切面。
 */
public final class 部件空间换算器 {
    private 部件空间换算器() {}

    // 渲染器静态变换不再硬编码：由 残缺渲染上下文 在渲染链上捕获（render HEAD 的 A0
    // 与 renderToBuffer 的 B 相减得到 X，见其 记录模型矩阵），任何 mod 渲染器自动正确。

    /**
     * 把一个部件的 initialPose 右乘进累积矩阵（在父累积基础上得到本部件的累积变换）。
     *
     * 用途：残肢实体渲染——残肢是"死"的刚体，按【初始姿态】摆出掉落瞬间的部件形状
     * （不跟随活体动画），与活体休息姿态视觉一致。
     * 复刻 MC {@code ModelPart.translateAndRotate}：先平移（像素 → /16 方块），
     * 再按 Z→Y→X 顺序旋转。
     *
     * @param 累积 父级累积矩阵（原地左乘本部件变换，调用后即为本部件累积矩阵）
     * @param pose 本部件 initialPose（像素单位平移 + 弧度旋转）
     */
    public static void 应用initialPose(Matrix4f 累积, net.minecraft.client.model.geom.PartPose pose) {
        累积.translate(pose.x / 16.0f, pose.y / 16.0f, pose.z / 16.0f);
        if (pose.zRot != 0.0f) {
            累积.rotateZ(pose.zRot);
        }
        if (pose.yRot != 0.0f) {
            累积.rotateY(pose.yRot);
        }
        if (pose.xRot != 0.0f) {
            累积.rotateX(pose.xRot);
        }
    }

    /**
     * 把一个部件【当前动画姿态】右乘进累积矩阵（在父累积基础上得到本部件的累积变换）。
     *
     * 复刻 MC {@code ModelPart.translateAndRotate}：先平移（x/y/z，像素 → /16 方块），
     * 再按 Z→Y→X 顺序旋转。姿态字段由 setupAnim 每帧写入（初始值 = initialPose）。
     *
     * 为什么切割用当前姿态而非 initialPose：
     * 切割发生在「命中之后、首次渲染」的那一刻——用当前姿态链换算切面，伤口焊到
     * 【刀真实碰到的材质位置】（目标举手时砍到的就是举起的手臂材质）。
     * 若用 initialPose，伤口会焊到静止姿态的对应位置，目标动作幅度越大、偏差越大。
     * 网格仍存部件本地空间，之后每帧由 MC 套用新动画姿态——只搬不切原则不变。
     *
     * @param 累积 父级累积矩阵（原地左乘本部件变换，调用后即为本部件累积矩阵）
     * @param 部件 模型部件（经 ModelPartAccessor 读当前姿态字段）
     */
    public static void 应用当前姿态(Matrix4f 累积, ModelPart 部件) {
        com.v2t.puellamagi.mixin.access.ModelPartAccessor 访问 = (com.v2t.puellamagi.mixin.access.ModelPartAccessor) (Object) 部件;
        累积.translate(访问.puella$getX() / 16.0f, 访问.puella$getY() / 16.0f, 访问.puella$getZ() / 16.0f);
        float zRot = 访问.puella$getZRot();
        if (zRot != 0.0f) {
            累积.rotateZ(zRot);
        }
        float yRot = 访问.puella$getYRot();
        if (yRot != 0.0f) {
            累积.rotateY(yRot);
        }
        float xRot = 访问.puella$getXRot();
        if (xRot != 0.0f) {
            累积.rotateX(xRot);
        }
    }

    /**
     * 破坏切面（实体本地空间）换算到某部件本地空间的结果。
     *
     * 用平面上两点（平面点、平面点+法线）经同一逆变换后相减得到部件空间法线，
     * 避免单独处理法线矩阵（逆转置）的符号/缩放纠结，含 Y 翻转也天然正确。
     *
     * @param 本地法线 部件本地空间下的平面法线（已归一化，正方向=保留侧）
     * @param D        部件本地空间下的平面方程 D 值（A·x+B·y+C·z+D=0）
     */
    public record 部件空间平面(Vector3f 本地法线, float D) {}

    /**
     * 把一条破坏切面从「实体本地空间」换算到「部件本地空间」。
     *
     * @param 切面        破坏切面（实体本地空间）
     * @param 部件累积矩阵 部件本地空间 → 实体脚底空间 的变换（由整体变换 + initialPose 链得到）
     * @return 部件本地空间下的平面（法线 + D），可直接喂给 {@link 残缺裁剪工具}
     */
    public static 部件空间平面 切面转部件空间(com.v2t.puellamagi.api.destruction.破坏切面 切面,
                                              Matrix4f 部件累积矩阵) {
        Matrix4f 逆 = new Matrix4f(部件累积矩阵).invert();

        Vec3 e点 = 切面.本地平面点();
        Vec3 e法 = 切面.本地平面法线();

        // 平面点 与 平面点+法线，各自经逆变换转入部件空间。
        Vector4f p0 = 逆.transform(new Vector4f((float) e点.x, (float) e点.y, (float) e点.z, 1.0f));
        Vector4f p1 = 逆.transform(new Vector4f(
                (float) (e点.x + e法.x), (float) (e点.y + e法.y), (float) (e点.z + e法.z), 1.0f));

        Vector3f n = new Vector3f(p1.x - p0.x, p1.y - p0.y, p1.z - p0.z);
        if (n.lengthSquared() > 1.0e-12f) {
            n.normalize();
        }
        // 平面方程 D = -dot(n, p0)，使保留侧 dot(n,点)+D >= 0。
        float D = -(n.x * p0.x + n.y * p0.y + n.z * p0.z);
        return new 部件空间平面(n, D);
    }

    /**
     * 把一个部件本地空间的点，正向变换回实体脚底本地空间（用于"是否落在切面覆盖盒内"判定）。
     *
     * @param x,y,z       部件本地空间坐标（方块单位）
     * @param 部件累积矩阵 部件本地空间 → 实体脚底空间 的变换
     * @return 实体脚底本地空间坐标
     */
    public static Vec3 部件点转实体空间(float x, float y, float z, Matrix4f 部件累积矩阵) {
        Vector4f p = 部件累积矩阵.transform(new Vector4f(x, y, z, 1.0f));
        return new Vec3(p.x, p.y, p.z);
    }
}