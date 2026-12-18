// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残缺多边形.java

package com.v2t.puellamagi.client.destruction;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 残缺多边形——裁剪后的一个面（通用肢体破坏系统，客户端）
 *
 * 存一个经顶点裁剪后保留的多边形：顶点列表（部件本地空间，顺序决定面朝向）+ 法线。
 * 一个原始 quad 被切割平面切过后可能变成 3~5 个顶点，渲染时转成三角形/退化 quad 输出。
 *
 * 独立于旧斩切系统的 {@code 裁剪多边形}：旧整套随旧系统删除，新系统不耦合它。
 */
public final class 残缺多边形 {

    /** 顶点列表（顺序决定面朝向） */
    public static List<List<net.minecraft.world.phys.Vec3>> 面环(List<残缺多边形> faces) {
        return faces.stream().map(face -> face.顶点列表.stream()
                .map(v -> new net.minecraft.world.phys.Vec3(v.x,v.y,v.z)).toList()).toList();
    }

    public final List<残缺顶点> 顶点列表;

    /** 面法线 */
    public final Vector3f 法线;

    public 残缺多边形(List<残缺顶点> 顶点列表, Vector3f 法线) {
        this.顶点列表 = 顶点列表;
        this.法线 = 法线;
    }

    /**
     * 转成 quad 列表（每个 quad 4 个顶点），供 VertexConsumer 逐 quad 输出。
     * - 3 顶点：重复末点形成退化 quad。
     * - 4 顶点：直接作为 quad。
     * - 5+ 顶点：扇形三角化后每三角补成退化 quad。
     *
     * @return quad 列表
     */
    public List<残缺顶点[]> 转换为Quad列表() {
        List<残缺顶点[]> 结果 = new ArrayList<>();
        int n = 顶点列表.size();
        if (n < 3) {
            return 结果;
        }
        if (n == 3) {
            结果.add(new 残缺顶点[]{
                    顶点列表.get(0), 顶点列表.get(1), 顶点列表.get(2), 顶点列表.get(2)});
        } else if (n == 4) {
            结果.add(new 残缺顶点[]{
                    顶点列表.get(0), 顶点列表.get(1), 顶点列表.get(2), 顶点列表.get(3)});
        } else {
            for (int i = 1; i < n - 1; i++) {
                结果.add(new 残缺顶点[]{
                        顶点列表.get(0), 顶点列表.get(i), 顶点列表.get(i + 1), 顶点列表.get(i + 1)});
            }
        }
        return 结果;
    }

    @Override
    public String toString() {
        return String.format("残缺多边形[%d顶点, 法线=(%.2f,%.2f,%.2f)]",
                顶点列表.size(), 法线.x, 法线.y, 法线.z);
    }
}
