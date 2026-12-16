// 文件路径: src/main/java/com/v2t/puellamagi/api/barrier/投射物拦截策略.java

package com.v2t.puellamagi.api.barrier;

import java.util.ArrayList;
import java.util.List;

/**
 * 投射物命中球形屏障时的处理策略。
 *
 * <p>不同屏障能力、乃至同一能力的不同使用者，都可以选择不同的拦截表现：
 * <ul>
 *   <li><b>反弹</b>：投射物按入射角反射弹开</li>
 *   <li><b>销毁</b>：投射物在接触点湮灭消失</li>
 *   <li><b>静止悬停</b>：投射物被困在球面上静止不动</li>
 * </ul>
 *
 * <h2>为什么带一个稳定 key</h2>
 * 本枚举既是"策略有哪几种"的<b>单一事实来源</b>，也要被玩家个人设置持久化到 NBT、
 * 经网络传输、以及被语言文件索引。枚举常量名是中文（可读性优先），直接拿去当存储键
 * 会把"显示名"和"存储键"绑成一件事——将来改名就等于破坏旧存档。
 *
 * <p>故每个常量自带一个英文 {@link #获取key()}：存储/网络/翻译键都用它，
 * 常量名怎么改都不影响数据。候选值列表也由本枚举导出（{@link #获取所有key()}），
 * 设置项那边不必再抄一份，新增一种策略只改这里。</p>
 */
public enum 投射物拦截策略 {

    /** 物理反弹：投射物按入射角反射，保留部分动能。 */
    反弹("bounce"),

    /** 销毁湮灭：投射物在接触点逐渐消散后消失。 */
    销毁("destroy"),

    /** 静止悬停：投射物速度归零，悬浮在球面上。 */
    静止悬停("hover");

    /** 存储/网络/翻译用的稳定英文键（跨版本不变）。 */
    private final String key;

    投射物拦截策略(String key) {
        this.key = key;
    }

    public String 获取key() {
        return key;
    }

    /**
     * 按 key 反查策略；找不到返回 {@code null}（由调用方回落到自己的默认值）。
     */
    public static 投射物拦截策略 按key查找(String key) {
        if (key == null) {
            return null;
        }
        for (投射物拦截策略 策略 : values()) {
            if (策略.key.equals(key)) {
                return 策略;
            }
        }
        return null;
    }

    /**
     * 导出全部候选 key（顺序即枚举声明顺序，也就是 UI 下拉里的顺序）。
     *
     * <p>给"多选型设置项"当候选值用：设置项只声明"我的候选来自这个枚举"，
     * 不自己列一遍，于是增删策略无需两处同步。</p>
     */
    public static List<String> 获取所有key() {
        List<String> 结果 = new ArrayList<>(values().length);
        for (投射物拦截策略 策略 : values()) {
            结果.add(策略.key);
        }
        return List.copyOf(结果);
    }
}
