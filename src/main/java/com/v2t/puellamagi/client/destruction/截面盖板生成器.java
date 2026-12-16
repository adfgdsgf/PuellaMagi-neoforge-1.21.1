// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/截面盖板生成器.java

package com.v2t.puellamagi.client.destruction;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 截面盖板生成器——把一次切割产生的截面封上（通用肢体破坏系统，客户端，阶段2）
 *
 * 为什么需要：网格裁剪后伤口是空心的（看得穿身体）。盖板 = 用切割平面与模型表面
 * 的全部交点焊成一个封闭轮廓、三角化，贴回切口——切口呈现实心的"肉截面"。
 *
 * 输入：某个切割平面在本部件上的全部切割边交点（由 残缺裁剪工具 分平面收集）。
 * 输出：一个盖板多边形（顶点按平面内绕质心角度排序成单环，法线 = 平面保留侧法线）。
 *
 * 适用范围说明（记录在案）：
 * - MC 模型部件基本是凸盒组合，一个平面在一个部件上通常只产生【单环】轮廓；
 *   本生成器按单环处理。若未来遇到单部件多环（如 U 形部件），环间会扇形桥接，
 *   属可接受的视觉瑕疵，届时再升级为多环分环处理。
 * - 盖板顶点携带交点插值出的 UV，渲染沿用实体贴图（肉截面观感）。
 */
public final class 截面盖板生成器 {
    private 截面盖板生成器() {}

    /** 焊点容差（方块单位）：小于此距离的交点视为同一点。 */
    private static final float 焊点容差 = 1e-4f;

    /**
     * 由某平面的全部切割交点构建盖板多边形。
     *
     * @param 交点     该平面在本部件上的全部切割边交点（可能含重复端点）
     * @param 平面法线 该平面的保留侧法线（部件本地空间，已归一化）
     * @return 盖板多边形；交点不足 3 个时返回 null（无截面可封）
     */
    public static 残缺多边形 构建盖板(List<残缺顶点> 交点, Vector3f 平面法线) {
        if (交点 == null || 平面法线 == null) {
            return null;
        }
        // 1. 焊接：容差内合并重复端点。
        List<残缺顶点> 焊后 = 焊接(交点);
        if (焊后.size() < 3) {
            return null;
        }

        // 2. 平面二维基：u/v 与法线正交（u 取与法线不近平行的参考轴叉积）。
        Vector3f 参考 = Math.abs(平面法线.x) < 0.9f ? new Vector3f(1.0f, 0.0f, 0.0f) : new Vector3f(0.0f, 1.0f, 0.0f);
        Vector3f u = new Vector3f(平面法线).cross(参考);
        if (u.lengthSquared() < 1e-12f) {
            u.set(1.0f, 0.0f, 0.0f);
        } else {
            u.normalize();
        }
        Vector3f v = new Vector3f(平面法线).cross(u).normalize();

        // 3. 质心（先算到临时量，再转 final 供排序 lambda 引用）。
        float 累加X = 0.0f, 累加Y = 0.0f, 累加Z = 0.0f;
        for (残缺顶点 顶 : 焊后) {
            累加X += 顶.x; 累加Y += 顶.y; 累加Z += 顶.z;
        }
        final float cx = 累加X / 焊后.size();
        final float cy = 累加Y / 焊后.size();
        final float cz = 累加Z / 焊后.size();

        // 4. 绕质心按平面内角度排序，连成单环。
        List<残缺顶点> 环 = new ArrayList<>(焊后);
        环.sort(Comparator.comparingDouble(顶 -> {
            float dx = 顶.x - cx, dy = 顶.y - cy, dz = 顶.z - cz;
            float pu = dx * u.x + dy * u.y + dz * u.z;
            float pv = dx * v.x + dy * v.y + dz * v.z;
            return Math.atan2(pv, pu);
        }));

        // 5. 绕向校正：Newell 法线应与平面法线同向（盖板面向保留侧），否则反转。
        if (!绕向一致(环, 平面法线)) {
            java.util.Collections.reverse(环);
        }

        return new 残缺多边形(环, new Vector3f(平面法线));
    }

    /** 容差焊接：按坐标容差合并相邻重复点（交点端点会重复出现）。 */
    private static List<残缺顶点> 焊接(List<残缺顶点> 交点) {
        List<残缺顶点> 结果 = new ArrayList<>();
        for (残缺顶点 顶 : 交点) {
            boolean 重复 = false;
            for (残缺顶点 已收 : 结果) {
                float dx = 已收.x - 顶.x, dy = 已收.y - 顶.y, dz = 已收.z - 顶.z;
                if (dx * dx + dy * dy + dz * dz <= 焊点容差 * 焊点容差) {
                    重复 = true;
                    break;
                }
            }
            if (!重复) {
                结果.add(顶);
            }
        }
        return 结果;
    }

    /** Newell 法线是否与给定法线同向（点积 >= 0）。 */
    private static boolean 绕向一致(List<残缺顶点> 环, Vector3f 法线) {
        float nx = 0.0f, ny = 0.0f, nz = 0.0f;
        int n = 环.size();
        for (int i = 0; i < n; i++) {
            残缺顶点 a = 环.get(i);
            残缺顶点 b = 环.get((i + 1) % n);
            nx += (a.y - b.y) * (a.z + b.z);
            ny += (a.z - b.z) * (a.x + b.x);
            nz += (a.x - b.x) * (a.y + b.y);
        }
        return nx * 法线.x + ny * 法线.y + nz * 法线.z >= 0.0f;
    }
}
