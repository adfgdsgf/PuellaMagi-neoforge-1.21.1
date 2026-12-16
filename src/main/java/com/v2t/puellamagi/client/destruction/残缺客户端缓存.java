// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残缺客户端缓存.java

package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.destruction.残缺数据;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 残缺客户端缓存——通用肢体破坏系统在客户端的只读镜像
 *
 * 设计定位：
 * - 这是服务端残缺能力（{@link com.v2t.puellamagi.api.destruction.I残缺能力}）在客户端的镜像。
 *   服务端权威，客户端只读不改——所有写入都来自同步包。
 * - 渲染层（ModelPart Mixin，步骤4）据此决定如何把定型残缺网格搬出来画（每帧只搬不切）。
 *
 * 空管道阶段（步骤2）：仅缓存破坏记录并打日志，用于验证整条管道是否通到客户端。
 */
public final class 残缺客户端缓存 {
    private 残缺客户端缓存() {}

    /** entityId → 残缺数据快照 */
    private static final Map<Integer, 残缺数据> 缓存 = new ConcurrentHashMap<>();

    /**
     * 用服务端同步来的快照整体覆盖某实体的本地镜像。
     *
     * @param entityId 实体网络ID
     * @param 数据     完整残缺数据快照（为空/无破坏时清除该实体缓存）
     */
    public static void 更新(int entityId, 残缺数据 数据) {
        if (数据 == null || 数据.是否为空()) {
            缓存.remove(entityId);
            // 切面清空（破坏恢复/实体完整）：连带清除定型网格与脏标记，恢复完整模型渲染。
            残缺网格缓存.清除(entityId);
            残肢碎块缓存.清除实体(entityId);
            身体地图.清除(entityId);
            几何捕获器.清除实体(entityId);
            残缺渲染上下文.清除静态变换缓存(entityId);
            PuellaMagi.LOGGER.debug("[残缺客户端缓存·清除] entityId={}", entityId);
            return;
        }
        缓存.put(entityId, 数据);
        // 切面变化（新破坏/同步快照）：标脏，强制下一次渲染基于最新切面重新捕获几何（切一次）。
        // 这是"只切一次"的触发点——非脏时渲染层纯搬不切。
        残缺网格缓存.标脏(entityId);
        PuellaMagi.LOGGER.debug("[残缺客户端缓存·更新] entityId={}, 切面数={}",
                entityId, 数据.数量());
    }

    /**
     * 获取某实体的残缺数据镜像。
     *
     * @param entityId 实体网络ID
     * @return 残缺数据；无则返回 null
     */
    public static 残缺数据 获取(int entityId) {
        return 缓存.get(entityId);
    }

    /** 清除某实体缓存（实体移出视野/销毁时）。 */
    public static void 清除(int entityId) {
        缓存.remove(entityId);
        残缺渲染上下文.清除静态变换缓存(entityId);
    }
}
