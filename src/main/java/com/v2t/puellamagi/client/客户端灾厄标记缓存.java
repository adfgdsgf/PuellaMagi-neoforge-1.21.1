// 文件路径: src/main/java/com/v2t/puellamagi/client/客户端灾厄标记缓存.java

package com.v2t.puellamagi.client;

import com.v2t.puellamagi.core.network.packets.s2c.灾厄标记同步包;

import java.util.Collections;
import java.util.List;

/**
 * 客户端灾厄标记缓存（纯客户端运行时数据，不持久化）
 *
 * <h2>存什么</h2>
 * 从服务端同步过来的"<b>本玩家</b>当前标记的目标列表"（含目标位置/强度/易损）。
 * 灾厄标记 HUD 读它在目标头顶绘制环形强度 + ×N.N 易损。
 *
 * <h2>数据流</h2>
 * 服务端每 tick（{@link com.v2t.puellamagi.core.network.packets.s2c.灾厄标记同步包}）全量下发 →
 * 本缓存全量替换 → HUD 渲染读取。断开连接时清空。
 *
 * <p>仿 {@link 客户端队伍缓存} 的纯静态缓存风格，单向接收、只读对外。</p>
 */
public final class 客户端灾厄标记缓存 {

    private 客户端灾厄标记缓存() {}

    /** 当前本玩家标记的目标列表（全量，每 tick 由同步包替换） */
    private static List<灾厄标记同步包.条目> 标记列表 = Collections.emptyList();

    /**
     * 全量替换标记列表（收到同步包时调用）
     */
    public static void 更新标记(List<灾厄标记同步包.条目> 列表) {
        标记列表 = (列表 == null) ? Collections.emptyList() : 列表;
    }

    /**
     * 获取当前标记列表（只读视图，供 HUD 遍历渲染）
     */
    public static List<灾厄标记同步包.条目> 获取标记列表() {
        return Collections.unmodifiableList(标记列表);
    }

    /**
     * 是否有任何标记（HUD 渲染前的快速短路）
     */
    public static boolean 有标记() {
        return !标记列表.isEmpty();
    }

    /**
     * 断开连接时清空
     */
    public static void 清除() {
        标记列表 = Collections.emptyList();
    }
}
