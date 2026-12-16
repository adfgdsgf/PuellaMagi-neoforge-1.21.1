package com.v2t.puellamagi.system.ability.time.epitaph;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 命运位置缓存 — 时删使用者命运帧位置的全局缓存
 *
 * 职责单一：维护「时删使用者UUID → 命运帧位置」的映射。
 *
 * 数据流：
 * - 写入：每tick由 复刻引擎.驱动实体帧() 在时删期间更新
 * - 读取：sendChanges 位置欺骗时由 EpitaphReplayServerEntityMixin 查询
 * - 清除：时删结束 / 玩家下线 / 服务器关闭
 *
 * 说明：原为 复刻引擎 的内部静态字段，批次2分层重构时抽离为独立类，
 * 让"位置欺骗数据"自成一体。复刻引擎通过转发方法对外暴露，保持调用方签名不变。
 */
public final class 命运位置缓存 {

    /** 时删使用者UUID → 命运帧位置 */
    private static final Map<UUID, 命运位置> 缓存 = new ConcurrentHashMap<>();

    private 命运位置缓存() {}

    /** 写入/更新某使用者的命运位置 */
    public static void 更新(UUID 使用者UUID, 命运位置 位置) {
        缓存.put(使用者UUID, 位置);
    }

    /** 获取某使用者的命运位置，null表示该实体不需要位置欺骗 */
    @Nullable
    public static 命运位置 获取(UUID 使用者UUID) {
        return 缓存.get(使用者UUID);
    }

    /** 该实体是否正在进行位置欺骗（有命运位置缓存即为是） */
    public static boolean 是否欺骗中(UUID 使用者UUID) {
        return 缓存.containsKey(使用者UUID);
    }

    /** 移除某使用者的命运位置（时删结束/下线时调用） */
    public static void 移除(UUID 使用者UUID) {
        缓存.remove(使用者UUID);
    }

    /** 清空全部（服务器关闭时调用） */
    public static void 清除全部() {
        缓存.clear();
    }
}
