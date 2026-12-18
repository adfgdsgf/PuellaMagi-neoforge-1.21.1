// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残缺网格缓存.java

package com.v2t.puellamagi.client.destruction;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 实体的本地定型网格。整套姿态采集完成后一次发布，后续动画直接沿用。 */
public final class 残缺网格缓存 {
    private 残缺网格缓存() {}

    public static Object 版本(int id) { return 网格表.get(id); }

    /** entityId → (部件名 → 该部件定型后的多边形列表) */
    private static final Map<Integer, Map<String, List<残缺多边形>>> 网格表 = new ConcurrentHashMap<>();

    /** 标脏集合：在内的实体需要在下次渲染时重新捕获几何（切一次）。 */
    private static final Map<Integer, Boolean> 脏标记 = new ConcurrentHashMap<>();

    // ==================== 脏标记（只切一次的开关） ====================

    /**
     * 标记某实体需要重新捕获几何（切面变化时由残缺客户端缓存调用）。
     * 新网格提交前保留上一版，用于取得命中时的身体姿态。
     *
     * @param entityId 实体网络ID
     */
    public static void 标脏(int entityId) {
        脏标记.put(entityId, Boolean.TRUE);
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

    // ==================== 定型网格存取 ====================

    /** 一次更换整版网格，直到所有部件收齐前仍使用上一版。 */
    static void 提交(int id, Map<String,List<残缺多边形>> meshes) {
        if (meshes.isEmpty()) 网格表.remove(id);
        else 网格表.put(id,Map.copyOf(meshes));
        脏标记.remove(id);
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
