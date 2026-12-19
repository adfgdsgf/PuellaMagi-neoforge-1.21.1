// 文件路径: src/main/java/com/v2t/puellamagi/client/gui/hud/灾厄标记HUD.java

package com.v2t.puellamagi.client.gui.hud;

import com.v2t.puellamagi.foundation.client.ui.界面字体;
import com.v2t.puellamagi.foundation.client.hud.世界锚定HUD基类;
import com.v2t.puellamagi.client.客户端灾厄标记缓存;
import com.v2t.puellamagi.core.config.灾厄配置;
import com.v2t.puellamagi.core.network.packets.s2c.灾厄标记同步包;
import com.v2t.puellamagi.system.settings.玩家设置管理器;
import com.v2t.puellamagi.foundation.math.数学工具;
import com.v2t.puellamagi.foundation.client.render.渲染工具;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * 灾厄标记 HUD（使用者私人视角 · 头顶显示被标记目标）
 *
 * <h2>显示什么</h2>
 * 把"本玩家标记的每个目标"投影到其头顶，绘制：
 * <ul>
 *     <li><b>强度环</b>：外圈红色环形进度（0~1），瞬时威胁等级，越满越近越危险——给"一眼直觉"。</li>
 *     <li><b>强度数字</b>：环中心精确百分比（0~100），给"精确值"。环=直觉、数字=精确，互补不冗余。</li>
 *     <li><b>易损徽章</b>：环右下角外侧 ×N.N 紫色数字，随时间累积的脆弱倍率。</li>
 * </ul>
 * 三者视觉语言天差地别（环=程度、中心整数=瞬时强度、×小数=累积倍数），玩家不会混淆。
 * "从下往上填充"样式特意留给未来嫌疑系统（嫌疑填满→转正式标记），此处不占用。
 *
 * <h2>骨架复用</h2>
 * 投影 / 维度过滤 / 按距离缩放 / 让避 / 逐项绘制调度等"世界锚定 HUD"通用流程，全部继承
 * {@link 世界锚定HUD基类}（模板方法）。本类只填差异点：数据源、强度阈值过滤、缩放档位、画什么。
 * 数据条目类型 = {@link 灾厄标记同步包.条目}（服务端算好的现成强度/易损值，客户端零公式复刻）。
 *
 * <h2>可见性</h2>
 * 数据由服务端只发给标记者本人（见 灾厄标记同步器），故 HUD 天然"仅使用者可见"，
 * 再受个人设置 {@code calamityMarkHud} 开关控制（灾厄权限项）。视野外直接不显示（不钉边缘，
 * 避免与队友头像 HUD 的边缘图标混淆）。
 */
public class 灾厄标记HUD extends 世界锚定HUD基类<灾厄标记同步包.条目> {

    public static final 灾厄标记HUD INSTANCE = new 灾厄标记HUD();

    // ==================== 尺寸 / 颜色 ====================

    /** 强度环基准半径（相对中心） */
    private static final float 强度环基准半径 = 5f;
    /** 强度环基准点尺寸（环的粗细） */
    private static final float 强度环基准点尺寸 = 1.4f;
    /**
     * 强度数字字号基准缩放：原版字体偏大（9px 高），需缩小才能塞进环内。
     * 最终字号缩放 = 距离缩放 × 本值，保证三位数"100"也能容于环中。
     */
    private static final float 强度数字基准缩放 = 0.55f;
    /** 让避基准碰撞半径（略大于环，保证分开后不糊） */
    private static final float 让避基准半径 = 7f;
    /** 头顶上方偏移（世界坐标，目标基准点之上再抬高） */
    private static final double 头顶偏移 = 1.0;

    // ---- 距离缩放档位：近大远小（尺度语义=整体缩放倍率）----
    /** 此距离内用最大缩放（贴脸不再更大） */
    private static final double 近距离 = 8.0;
    /** 此距离用基准缩放（1.0） */
    private static final double 基准距离 = 24.0;
    /** 此距离及以外用最小缩放 */
    private static final double 远距离 = 64.0;
    private static final float 最大缩放 = 1.8f;
    private static final float 基准缩放 = 1.0f;
    private static final float 最小缩放 = 0.5f;

    private static final int 强度环色 = 0xFFFF3030;      // 强度环·鲜红
    private static final int 强度环轨道色 = 0x60000000;  // 环底轨道·半透明黑
    private static final int 强度数字色 = 0xFFFFFFFF;    // 环心强度数字·白
    private static final int 强度数字阴影色 = 0xFF400808; // 数字阴影·暗红，配白字在红环中最清晰
    private static final int 易损文字色 = 0xFFCC66FF;    // 易损·紫
    private static final int 易损阴影色 = 0xFF200030;

    /** 易损低于此值视为"无意义"（=最低倍率1.0附近），不画徽章避免刷屏 */
    private static final float 易损显示阈值 = 1.05f;

    private 灾厄标记HUD() {}

    // ==================== 启用 / 数据源 ====================

    @Override
    protected boolean 是否启用(Minecraft mc) {
        if (!客户端灾厄标记缓存.有标记()) return false;
        // 仅使用者本人会收到数据，这里再受个人设置开关控制
        return 玩家设置管理器.获取布尔(mc.player, "calamityMarkHud");
    }

    /** 标记数据由服务端算好、无需按帧插值，故忽略 partialTick */
    @Override
    protected Iterable<? extends 灾厄标记同步包.条目> 获取数据源(float partialTick) {
        return 客户端灾厄标记缓存.获取标记列表();
    }

    // ==================== 条目字段映射 ====================

    @Override
    protected ResourceLocation 获取维度(灾厄标记同步包.条目 条目) {
        return 条目.维度();
    }

    @Override
    protected double 获取世界X(灾厄标记同步包.条目 条目) {
        return 条目.x();
    }

    @Override
    protected double 获取世界Y(灾厄标记同步包.条目 条目) {
        return 条目.y();
    }

    @Override
    protected double 获取世界Z(灾厄标记同步包.条目 条目) {
        return 条目.z();
    }

    // ==================== 过滤 / 钩子 ====================

    /**
     * 最大可视范围：强度低于"半程威胁度"（贴近度0.5对应的强度）的目标不显示。
     * 即只在目标进入"比半程更近"的区域时才显示标记，避免远处一堆小图标干扰视野。
     */
    @Override
    protected boolean 通过过滤(Minecraft mc, 灾厄标记同步包.条目 条目, double 距离) {
        float 显示阈值强度 = 灾厄配置.获取半程威胁度() / 100.0f;
        return 条目.强度() >= 显示阈值强度;
    }

    @Override
    protected double 获取头顶偏移() {
        return 头顶偏移;
    }

    /** 视野外直接不显示（不钉边缘，避免与队友头像 HUD 混淆） */
    @Override
    protected boolean 是否钉边缘() {
        return false;
    }

    /** 多个标记靠近时互相推开 */
    @Override
    protected boolean 是否让避() {
        return true;
    }

    /** 让避半径随缩放变化：大环占更大空间，避免缩放后仍重叠或过度分离 */
    @Override
    protected float 让避半径(灾厄标记同步包.条目 条目, float 尺度) {
        return 让避基准半径 * 尺度;
    }

    /**
     * 尺度语义 = 整体缩放倍率：近(≤近距离)最大、基准距离=1.0、远(≥远距离)最小，区间内线性。
     * 复用 {@link 数学工具#距离分段映射} 的近/中/远三段线性，不再各自重写分段。
     */
    @Override
    protected float 计算尺度(double 距离, boolean 在边缘) {
        return 数学工具.距离分段映射(距离,
                近距离, 基准距离, 远距离,
                最大缩放, 基准缩放, 最小缩放);
    }

    // ==================== 绘制 ====================

    /**
     * 绘制单个标记：强度环（底轨道+前景）→ 环心强度百分比数字 → 易损徽章。
     * 环、数字、易损共用同一浮点中心，所有尺寸按该项缩放倍率缩放，保证居中。
     */
    @Override
    protected void 绘制(GuiGraphics graphics, Minecraft mc, 锚定项<灾厄标记同步包.条目> 项) {
        float cx = 项.屏幕X();
        float cy = 项.屏幕Y();
        float s = 项.尺度;
        float 强度 = 项.数据.强度();
        float 易损 = 项.数据.易损();

        // 按缩放算出本项实际尺寸
        float 环半径 = 强度环基准半径 * s;
        int 环点尺寸 = Math.max(1, Math.round(强度环基准点尺寸 * s));

        // 强度环（绕中心一圈，带半透明底轨道）——浮点中心
        渲染工具.绘制环形进度带轨道(graphics, cx, cy, 环半径, 强度,
                环点尺寸, 强度环色, 强度环轨道色);

        // 环心强度百分比数字（替代旧色块图标），随距离缩放、围绕中心精确居中
        String 强度文本 = String.valueOf(Math.round(强度 * 100));
        渲染工具.绘制缩放居中文本(graphics, 界面字体.获取(), 强度文本,
                cx, cy, s * 强度数字基准缩放, 强度数字色, 强度数字阴影色);

        // 易损徽章（环外正下方偏右 ×N.N，仅在有意义时显示）
        if (易损 >= 易损显示阈值) {
            String 文本 = "×" + String.format("%.1f", 易损);
            // 锚到环外底部：x 略偏右，y 落在环底边缘之外 1px，避免被红环点/中心数字遮挡
            int ex = Math.round(cx + 环半径 * 0.6f);
            int ey = Math.round(cy + 环半径 + 1f);
            渲染工具.绘制阴影文本(graphics, 界面字体.获取(), Component.literal(文本),
                    ex, ey, 易损文字色, 易损阴影色);
        }
    }
}
