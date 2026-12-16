// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残肢碎块缓存.java

package com.v2t.puellamagi.client.destruction;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 残肢碎块缓存——一次切割里【丢弃侧】几何的客户端存储（通用肢体破坏系统）
 *
 * 与 {@link 残缺网格缓存} 是同一次切割的两半，职责严格互补：
 * - 残缺网格缓存：保留侧定型网格 → 活体身上"缺了一块"的观感。
 * - 本缓存：丢弃侧碎块网格 → 掉落的残肢实体画的就是"刀真正切下来的那块"。
 *
 * 为什么残肢必须画碎块、不能画整个部件：
 * 一刀砍到"头 + 一小块身体"时，身体部件是【被剖】的——它的丢弃侧只有薄薄一层。
 * 若残肢渲染读原始部件网格，掉下来的会是一整个身体，与刀口完全不符（反直觉）。
 *
 * 键 = (被切实体网络ID, cutId)：
 * - 每个跟踪客户端都会各自对同一份破坏切面切一次，所以每个客户端都能自行填充本缓存，
 *   不需要网络传输网格（端划分铁律：mesh 是客户端产物）。
 * - 残肢实体只需带上 (来源实体ID, cutId, 部件名单) 就能反查到自己的几何。
 *
 * 坐标空间：与保留侧一致，全部是【部件本地空间】（方块单位，不含动画/摄像机），
 * 渲染时由部件姿态链摆出形状。
 */
public final class 残肢碎块缓存 {
    private 残肢碎块缓存() {}

    /** (来源实体ID, cutId) → (部件名 → 该部件在这一刀丢弃侧的碎块网格) */
    private static final Map<Long, Map<String, List<残缺多边形>>> 碎块表 = new ConcurrentHashMap<>();

    /** 把 (实体ID, cutId) 压成一个 long 键（高32位实体ID，低32位 cutId）。 */
    private static long 键(int 来源实体ID, int cutId) {
        return ((long) 来源实体ID << 32) | (cutId & 0xFFFFFFFFL);
    }

    /**
     * 写入某部件在某次切割丢弃侧的碎块网格（几何捕获时调用）。
     *
     * 【写一次即冻结】：同一 (实体, cutId, 部件) 只接受第一次写入。
     * 碎块是"刀落下那一刻切下来的那块"，它已经离体、由残肢实体自己带着走。
     * 而本系统每次新破坏都会对全部切面重跑捕获（活体定型网格必须含所有刀口），
     * 那时目标的动画姿态早已不同，重算出的旧碎块形状会略有出入——
     * 若允许覆盖，已经掉在地上的残肢会凭空变形。冻结是"切一次只搬不切"在碎块上的同一条原则。
     */
    public static void 设置(int 来源实体ID, int cutId, String 部件名, List<残缺多边形> 网格) {
        if (网格 == null || 网格.isEmpty()) {
            return;
        }
        碎块表.computeIfAbsent(键(来源实体ID, cutId), k -> new ConcurrentHashMap<>())
                .putIfAbsent(部件名, 网格);
    }

    /**
     * 取某次切割的全部丢弃侧碎块（残肢渲染时调用）。
     *
     * @return 部件名 → 碎块网格；本客户端没参与过这次切割（或已清理）时返回 null
     */
    public static Map<String, List<残缺多边形>> 获取(int 来源实体ID, int cutId) {
        return 碎块表.get(键(来源实体ID, cutId));
    }

    /** 清除某实体的全部碎块（该实体移除/破坏恢复时）。 */
    public static void 清除实体(int 来源实体ID) {
        碎块表.keySet().removeIf(键 -> (int) (键 >> 32) == 来源实体ID);
    }

    /** 清除全部（客户端断开连接时）。 */
    public static void 清除全部() {
        碎块表.clear();
    }
}
