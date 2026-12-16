// 文件路径: src/main/java/com/v2t/puellamagi/api/settings/I玩家设置.java

package com.v2t.puellamagi.api.settings;

import net.minecraft.nbt.CompoundTag;

/**
 * 玩家个人设置接口（与队伍解耦的"我自己的行为开关"）
 *
 * <h2>它是什么</h2>
 * 一组挂在<b>玩家自身</b>的个人偏好（友伤、时停觉醒、各类 HUD 显示、投射物拦截方式……）。
 * 这些设置语义上都是"我自己怎么表现/我对别人开放什么"，与是否在队伍<b>无关</b>——
 * 独狼玩家同样拥有这份设置。故载体是玩家 Capability，而非队伍数据。
 *
 * <h2>为什么用 key 访问而非一堆 getter/setter</h2>
 * 配置项会持续增加。用统一的 key 读写，让 UI 遍历渲染、网络同步、跨系统查询都走同一套通道，
 * 新增项只需往 {@link 玩家设置项} 枚举里加一行，载体/同步/UI 全部自动支持，
 * 无需到处改 switch（禁止硬编码）。
 *
 * <h2>只有一种存储：选项 key</h2>
 * 所有设置项都是"从候选值里选一个"（见 {@link 玩家设置项}），故底层只存
 * <b>选中的选项 key</b>。{@link #获取布尔} / {@link #设置布尔} 是布尔项上的
 * 派生视图（{@link 布尔选项} 负责换算），存在的意义只是让已有调用方读起来自然，
 * 它们<b>不构成第二套存储</b>。
 *
 * <p>所有合法 key 由 {@link 玩家设置项} 定义。非法 key 读返回默认/false、写被忽略。</p>
 */
public interface I玩家设置 {

    /**
     * 按 key 读取某项当前选中的选项。
     *
     * @param key 设置项键名（见 {@link 玩家设置项} 的 key）
     * @return 选中的选项 key；未设置则为该项默认值；key 非法时返回 {@code null}
     */
    String 获取选项(String key);

    /**
     * 按 key 写入某项的选中选项。
     *
     * @param key 设置项键名
     * @param 选项 选项 key，须属于该项候选值
     * @return 是否写入成功（key 与选项都合法）
     */
    boolean 设置选项(String key, String 选项);

    /**
     * 布尔视图：读取某个布尔设置项。
     *
     * @param key 设置项键名
     * @return 该项的值；key 非法时返回 false
     */
    boolean 获取布尔(String key);

    /**
     * 布尔视图：写入某个布尔设置项。
     *
     * @param key   设置项键名
     * @param value 新值
     * @return 是否写入成功（key 合法）
     */
    boolean 设置布尔(String key, boolean value);

    /**
     * 序列化全部设置到 NBT（持久化用）
     */
    CompoundTag 写入NBT();

    /**
     * 从 NBT 还原全部设置（缺失的项用默认值）
     */
    void 从NBT读取(CompoundTag tag);
}
