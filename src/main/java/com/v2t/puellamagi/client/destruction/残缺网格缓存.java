// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残缺网格缓存.java

package com.v2t.puellamagi.client.destruction;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 残缺网格缓存——客户端「定型网格」存储（通用肢体破坏系统）
 *
 * 这是"切一次只搬不切"的承载处，是新视觉的核心数据结构：
 * - 每个实体的每个部件，被破坏切面切一次后的定型多边形（部件本地空间）存在这里。
 * - 渲染层（ModelPart Mixin，步骤4）每帧只从这里取出来画，绝不重切。
 *
 * 与旧 {@code 裁剪模型缓存} 的根本区别：
 * - 旧的每帧 compile 重切（缓存失效就重算，且矩阵带视角）→ 飘。
 * - 新的只在「切面变化」时标脏，下一次渲染切一次后清脏，之后纯搬。
 *
 * 脏标记（dirty）机制——「只切一次」的关键：
 * - 残缺客户端缓存收到新切面快照时，对该实体标脏。
 * - 渲染层发现某实体为脏 → 执行一次几何捕获（逐部件切）→ 写入本缓存 → 清脏。
 * - 非脏时渲染层直接取本缓存的定型网格，不进入任何切割计算。
 *
 * 坐标空间：存储的多边形顶点均在【部件本地空间】（不含视角/动画），
 * 渲染时由 MC 的部件姿态矩阵自动套上去，残缺随动画跟随。
 *
 * 线程：写入/读取都在客户端渲染线程，用 ConcurrentHashMap 防御跨线程清理。
 */
public final class 残缺网格缓存 {
    private 残缺网格缓存() {}

    /** entityId → (部件名 → 该部件定型后的多边形列表) */
    private static final Map<Integer, Map<String, List<残缺多边形>>> 网格表 = new ConcurrentHashMap<>();

    /** 标脏集合：在内的实体需要在下次渲染时重新捕获几何（切一次）。 */
    private static final Map<Integer, Boolean> 脏标记 = new ConcurrentHashMap<>();

    // ==================== 脏标记（只切一次的开关） ====================

    /**
     * 标记某实体需要重新捕获几何（切面变化时由残缺客户端缓存调用）。
     * 同时清掉旧的定型网格，强制下次渲染基于最新切面重切一次。
     *
     * @param entityId 实体网络ID
     */
    public static void 标脏(int entityId) {
        脏标记.put(entityId, Boolean.TRUE);
        网格表.remove(entityId);
    }

    /**
     * 该实体是否需要重新捕获几何。
     *
     * @param entityId 实体网络ID
     * @return true=脏，需切一次
     */
    public static boolean 是否脏(int entityId) {
        return 脏标记.getOrDefault(entityId, Boolean.FALSE);
    }

    /**
     * 清除脏标记（几何捕获完成后调用）。
     *
     * @param entityId 实体网络ID
     */
    public static void 清脏(int entityId) {
        脏标记.remove(entityId);
    }

    // ==================== 定型网格存取 ====================

    /**
     * 写入某实体某部件的定型网格（几何捕获一次后调用）。
     *
     * @param entityId 实体网络ID
     * @param 部件名   ModelPart 名称
     * @param 多边形列表 该部件被切后保留的定型多边形（部件本地空间）
     */
    public static void 设置部件网格(int entityId, String 部件名, List<残缺多边形> 多边形列表) {
        网格表.computeIfAbsent(entityId, k -> new ConcurrentHashMap<>())
                .put(部件名, 多边形列表);
    }

    /**
     * 取某实体某部件的定型网格（渲染层每帧调用，只搬不切）。
     *
     * @param entityId 实体网络ID
     * @param 部件名   ModelPart 名称
     * @return 定型多边形列表；该部件未被捕获时返回 null（走原版渲染）
     */
    public static List<残缺多边形> 获取部件网格(int entityId, String 部件名) {
        Map<String, List<残缺多边形>> 实体网格 = 网格表.get(entityId);
        if (实体网格 == null) return null;
        return 实体网格.get(部件名);
    }

    /**
     * 某实体是否已有任何定型网格（渲染层快速短路用）。
     *
     * @param entityId 实体网络ID
     * @return true=有定型网格
     */
    public static boolean 有网格(int entityId) {
        Map<String, List<残缺多边形>> 实体网格 = 网格表.get(entityId);
        return 实体网格 != null && !实体网格.isEmpty();
    }

    /**
     * 获取某实体所有已捕获的部件名（渲染层判定某部件是否被本系统接管用）。
     *
     * @param entityId 实体网络ID
     * @return 部件名集合（只读）；无则空集合
     */
    public static java.util.Set<String> 获取已捕获部件(int entityId) {
        Map<String, List<残缺多边形>> 实体网格 = 网格表.get(entityId);
        if (实体网格 == null) return Collections.emptySet();
        return Collections.unmodifiableSet(实体网格.keySet());
    }

    // ==================== 清理 ====================

    /** 清除某实体的定型网格与脏标记（实体移除/破坏恢复时）。 */
    public static void 清除(int entityId) {
        网格表.remove(entityId);
        脏标记.remove(entityId);
    }

    /** 清除全部（客户端断开连接时）。 */
    public static void 清除全部() {
        网格表.clear();
        脏标记.clear();
    }
}
