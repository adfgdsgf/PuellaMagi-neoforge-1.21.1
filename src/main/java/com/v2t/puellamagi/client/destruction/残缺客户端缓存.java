// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残缺客户端缓存.java

package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.魔法少女模组;
import com.v2t.puellamagi.api.destruction.残缺数据;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 服务端残缺快照及其渲染派生数据的生命周期入口。 */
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
    public static void 更新(int entityId, 残缺数据 数据, int 新切面) {
        if (数据 == null || 数据.是否为空()) {
            清除(entityId);
            魔法少女模组.LOGGER.debug("[残缺客户端缓存·清除] entityId={}", entityId);
            return;
        }
        伤口过渡.取消(entityId);
        var p=net.minecraft.client.Minecraft.getInstance().player;
        boolean visible=新切面>=0 && p!=null && p.getId()==entityId
                && com.v2t.puellamagi.api.destruction.身体机能.读取(p).视力()>0;
        缓存.put(entityId, 数据);
        if (visible) com.v2t.puellamagi.client.animation.视线交接.失去视野(entityId,新切面);
        if (新切面>=0) 几何捕获器.新命中(entityId,新切面);
        // 切面变化（新破坏/同步快照）：标脏，强制下一次渲染基于最新切面重新捕获几何（切一次）。
        // 这是"只切一次"的触发点——非脏时渲染层纯搬不切。
        残缺网格缓存.标脏(entityId);
        魔法少女模组.LOGGER.debug("[残缺客户端缓存·更新] entityId={}, 切面数={}",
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

    /** 来源离开追踪范围后，独立掉落件仍可能正在录制。 */
    public static void 清除(int entityId) {
        伤口过渡.取消(entityId);
        缓存.remove(entityId);
        残缺网格缓存.清除(entityId);
        身体地图.清除(entityId);
        几何捕获器.清除实体(entityId);
        残肢碎块缓存.清除实体(entityId);
    }

    public static void 清除全部() {
        伤口过渡.清除全部();
        com.v2t.puellamagi.client.animation.视线交接.清除();
        缓存.clear();
        残缺网格缓存.清除全部();
        残肢碎块缓存.清除全部();
        残肢实体渲染器.清除全部();
        身体地图.清除全部();
        几何捕获器.清除全部();
        残缺渲染上下文.清除全部();
        模型部件映射器.清除全部();
    }
}
