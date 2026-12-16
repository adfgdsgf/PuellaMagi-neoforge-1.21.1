// 文件路径: src/main/java/com/v2t/puellamagi/api/settings/布尔选项.java

package com.v2t.puellamagi.api.settings;

import java.util.List;

/**
 * 布尔设置项的候选值定义（"关 / 开"两个选项）。
 *
 * <h2>为什么布尔也走"候选值"</h2>
 * 设置项本质都是<b>从若干候选值里选一个</b>：开关是两个候选、下拉是多个候选。
 * 若把布尔单独做成一套存储/同步/渲染，多选再做一套，就会出现两条并行的通道——
 * 新增一项要想"这是哪一套"，而两套之间的差异迟早会长成不一致的行为。
 *
 * <p>故把布尔并入统一模型：它只是候选值恰好为 {@link #关} / {@link #开} 的特例。
 * 载体只认"选项 key"，{@code 获取布尔} 退化为一层派生视图，
 * 已有的调用方（友伤、时停觉醒等）一行都不用改。</p>
 *
 * <h2>为什么单独一个类而不是塞进枚举</h2>
 * {@link 玩家设置项} 的<b>常量构造过程</b>早于它自己的静态字段初始化，
 * 在构造器里引用本枚举的静态常量会拿到 null。放在独立类里则各自初始化，互不牵扯。
 */
public final class 布尔选项 {

    private 布尔选项() {
        throw new UnsupportedOperationException("常量类不可实例化");
    }

    /** 关（false）对应的选项 key。 */
    public static final String 关 = "off";

    /** 开（true）对应的选项 key。 */
    public static final String 开 = "on";

    /** 布尔项的候选值列表（顺序 = UI 里的顺序）。 */
    public static final List<String> 候选 = List.of(关, 开);

    /** 布尔 → 选项 key。 */
    public static String 由布尔(boolean 值) {
        return 值 ? 开 : 关;
    }

    /** 选项 key → 布尔（非 {@link #开} 一律视为关，容错非法值）。 */
    public static boolean 转布尔(String 选项) {
        return 开.equals(选项);
    }
}
