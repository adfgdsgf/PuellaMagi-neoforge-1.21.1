// 文件路径: src/main/java/com/v2t/puellamagi/api/destruction/破坏切面.java

package com.v2t.puellamagi.api.destruction;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 破坏切面（BreakCut）——一次破坏在【实体本地空间】的几何事实
 *
 * 这是通用肢体破坏系统"切一次只搬不切"的轻量数据单元，是该实体被破坏成什么样的唯一几何真相。
 * 它【不含任何模型 mesh】——只是一个无限切割平面 + 一个覆盖范围 + 标识。
 * 服务端只算/存/同步本对象；客户端收到后才据此把模型顶点切一次（mesh 是客户端产物）。
 *
 * 坐标系约定（极其重要，与旧斩击平面一致）：
 * - 点、法线、覆盖范围全部存在【实体本地空间】（原点=实体脚底，坐标轴随实体 bodyYaw 朝向）。
 * - 命中瞬间由世界空间一次性换算得到，之后永久以本地空间存储；
 *   渲染/判定阶段绝不回到世界/屏幕空间重算——这是"切口随实体转身固定、不漂移"的根本。
 *
 * 法线方向语义：
 * - 平面法线指向【保留侧】。点 P 的有符号距离 = dot(P - 平面点, 法线)：
 *   >= 0 在保留侧（保留渲染），< 0 在丢弃侧（被切掉）。
 *
 * 有界覆盖：
 * - 仅当点同时落在 {@link #本地覆盖} 内才受本切面影响，范围外原样保留（"扫到哪才切到哪"）。
 *
 * 不可变值对象。
 *
 * @param 本地平面点   切割平面上一点（实体本地空间）
 * @param 本地平面法线 切割平面法线（实体本地空间，已归一化，正方向=保留侧）
 * @param 本地覆盖     这次破坏实际扫到的立体区域（实体本地空间轴对齐盒）
 * @param cutId       本次破坏唯一标识（同一次破坏共享，便于整组恢复）
 * @param 触发源       触发来源标签（如 "slash"），仅作元数据/调试，通用逻辑不据此分支
 * @param 存储偏航     命中瞬间目标的身体偏航角（度）。本地空间坐标轴随此角旋转，
 *                     客户端把切面换算进模型空间时必须用它精确还原（切面是"命中那一刻"
 *                     焊死在身体上的，之后目标转身不影响已存切面）
 */
public record 破坏切面(
        Vec3 本地平面点,
        Vec3 本地平面法线,
        AABB 本地覆盖,
        int cutId,
        String 触发源,
        float 存储偏航
) {

    /**
     * 实体本地空间覆盖盒的合理界限（数据卫生护栏）：
     * 任何生物的本地空间（原点=脚底）中，身体几何只存在于这些界限内；
     * 覆盖盒超出 = 历史坏构建写入的垃圾数据（曾出现横跨上百格的覆盖盒），
     * 载入时直接丢弃，避免其污染后续所有切割判定。
     */
    private static final double 覆盖盒合理水平界 = 16.0;
    private static final double 覆盖盒合理下界 = -4.0;
    private static final double 覆盖盒合理上界 = 16.0;

    /**
     * 是否是一份几何合理的切面（数据合法性校验）。
     * 判定：覆盖盒体积为正、所有坐标有限、且落在实体本地空间的合理界限内。
     *
     * @return true=合理；false=垃圾数据（应丢弃）
     */
    public boolean 是否几何合理() {
        if (!Double.isFinite(本地覆盖.minX) || !Double.isFinite(本地覆盖.maxX)
                || !Double.isFinite(本地覆盖.minY) || !Double.isFinite(本地覆盖.maxY)
                || !Double.isFinite(本地覆盖.minZ) || !Double.isFinite(本地覆盖.maxZ)) {
            return false;
        }
        if (本地覆盖.minX >= 本地覆盖.maxX
                || 本地覆盖.minY >= 本地覆盖.maxY
                || 本地覆盖.minZ >= 本地覆盖.maxZ) {
            return false;
        }
        return Math.abs(本地覆盖.minX) <= 覆盖盒合理水平界
                && Math.abs(本地覆盖.maxX) <= 覆盖盒合理水平界
                && Math.abs(本地覆盖.minZ) <= 覆盖盒合理水平界
                && Math.abs(本地覆盖.maxZ) <= 覆盖盒合理水平界
                && 本地覆盖.minY >= 覆盖盒合理下界
                && 本地覆盖.maxY <= 覆盖盒合理上界;
    }

    /**
     * 计算一个点（实体本地空间）相对本切面的有符号距离。
     *
     * @param 点 待判定点（实体本地空间）
     * @return >= 0 保留侧，< 0 丢弃侧
     */
    public double 有符号距离(Vec3 点) {
        return 点.subtract(本地平面点).dot(本地平面法线);
    }

    /**
     * 判断一个点（实体本地空间）是否落在本切面的覆盖范围内。
     * 裁剪/判定前应先用此过滤，范围外的几何不参与切割。
     *
     * @param 点 待判定点（实体本地空间）
     * @return true=在覆盖范围内
     */
    public boolean 在覆盖内(Vec3 点) {
        return 本地覆盖.contains(点.x, 点.y, 点.z);
    }

    // ==================== 存储空间 ↔ 世界空间 ====================

    /**
     * 把一个【本切面存储空间】的方向量转回世界方向。
     *
     * 存储空间的坐标轴随 {@link #存储偏航} 旋转（见 {@code 破坏服务.绕Y逆旋转} 的逆运算），
     * 所以任何要回到世界的方向量都必须经这一步。封装在此处的理由（单一真相）：
     * 掉落初速、诊断可视化等多处都需要它，各自手写同一段三角函数必然迟早写歪一处。
     *
     * @param 存储向量 存储空间方向量（不含平移）
     * @return 世界方向量
     */
    public Vec3 存储向量转世界(Vec3 存储向量) {
        double 弧度 = Math.toRadians(存储偏航);
        double cos = Math.cos(弧度), sin = Math.sin(弧度);
        return new Vec3(
                存储向量.x * cos + 存储向量.z * sin,
                存储向量.y,
                -存储向量.x * sin + 存储向量.z * cos);
    }

    /**
     * 把一个【本切面存储空间】的点转回世界坐标。
     *
     * @param 存储点   存储空间坐标（原点=实体脚底）
     * @param 实体位置 实体当前世界位置（脚底）
     * @return 世界坐标
     */
    public Vec3 存储点转世界(Vec3 存储点, Vec3 实体位置) {
        return 存储向量转世界(存储点).add(实体位置);
    }

    // ==================== 网络/存档序列化 ====================

    public void 写入(FriendlyByteBuf buf) {
        buf.writeDouble(本地平面点.x);
        buf.writeDouble(本地平面点.y);
        buf.writeDouble(本地平面点.z);
        buf.writeDouble(本地平面法线.x);
        buf.writeDouble(本地平面法线.y);
        buf.writeDouble(本地平面法线.z);
        buf.writeDouble(本地覆盖.minX);
        buf.writeDouble(本地覆盖.minY);
        buf.writeDouble(本地覆盖.minZ);
        buf.writeDouble(本地覆盖.maxX);
        buf.writeDouble(本地覆盖.maxY);
        buf.writeDouble(本地覆盖.maxZ);
        buf.writeVarInt(cutId);
        buf.writeUtf(触发源);
        buf.writeFloat(存储偏航);
    }

    public static 破坏切面 读取(FriendlyByteBuf buf) {
        Vec3 点 = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        Vec3 法线 = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        AABB 覆盖 = new AABB(
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readDouble(), buf.readDouble());
        int id = buf.readVarInt();
        String 源 = buf.readUtf();
        float 偏航 = buf.readFloat();
        return new 破坏切面(点, 法线, 覆盖, id, 源, 偏航);
    }

    @Override
    public String toString() {
        return String.format(
                "破坏切面[cutId=%d, 触发源=%s, 偏航=%.1f, 点=(%.2f,%.2f,%.2f), 法线=(%.2f,%.2f,%.2f), 覆盖=%s]",
                cutId, 触发源, 存储偏航,
                本地平面点.x, 本地平面点.y, 本地平面点.z,
                本地平面法线.x, 本地平面法线.y, 本地平面法线.z, 本地覆盖);
    }
}
