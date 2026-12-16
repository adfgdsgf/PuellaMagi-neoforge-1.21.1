// 文件路径: src/main/java/com/v2t/puellamagi/client/gui/hud/世界锚定HUD基类.java

package com.v2t.puellamagi.client.gui.hud;

import com.v2t.puellamagi.util.HUD让避工具;
import com.v2t.puellamagi.util.投影工具;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 世界锚定 HUD 基类（模板方法 · 泛型 · 把"世界中某目标"投影到屏幕头顶绘制的通用骨架）
 *
 * <h2>解决什么</h2>
 * 队友头像 HUD、灾厄标记 HUD 等"跟着世界里某个目标走"的 HUD，流程几乎一致：
 * 守卫 → 遍历目标 → 维度过滤 → 算距离 → 投影到屏幕 → 视野外处理 → 按距离缩放 → （可选让避）→ 逐项绘制。
 * 唯一不同的只是"目标从哪来、画成什么样、几个开关"。本基类把<b>整条流程</b>封死在 {@link #render} 里，
 * 把差异点下沉为抽象方法 / 钩子方法，子类只填"画什么"与开关，杜绝重复骨架。
 *
 * <h2>泛型 T</h2>
 * T 是子类的数据条目类型（如队友位置项、灾厄标记条目）。基类不关心 T 的具体形态，
 * 只通过 {@link #获取世界X}/{@link #获取世界Y}/{@link #获取世界Z}/{@link #获取维度} 等抽象方法
 * 向子类索取所需信息，做到"骨架与数据形态解耦"。
 *
 * <h2>尺度（尺度参数）</h2>
 * 每个目标按距离算出一个 float「尺度」，其<b>语义由子类自定义</b>：
 * 队友 HUD 把它当"头像像素边长"，灾厄 HUD 把它当"整体缩放倍率"。基类只负责算出并携带，
 * 绘制时交还子类解释，避免把"像素 vs 倍率"的差异硬塞进基类。
 *
 * <h2>让避</h2>
 * 若 {@link #是否让避()} 为真，调用通用 {@link HUD让避工具} 把屏幕上重叠的项推开；
 * 让避碰撞半径由 {@link #让避半径} 钩子按"数据 + 尺度"给出。不让避的子类该钩子无效。
 *
 * @param <T> 子类的数据条目类型
 */
public abstract class 世界锚定HUD基类<T> implements LayeredDraw.Layer {

    // ==================== 单帧渲染项 ====================

    /**
     * 单帧投影后的渲染项：包装一个数据条目 + 其屏幕位置 + 距离 + 尺度，并实现让避接口。
     *
     * <p>纯数据载体（静态嵌套，不回调外部类）：让避半径在创建时由基类调子类钩子算好存入，
     * 让 {@link HUD让避工具.I让避元素#获取半径()} 直接返回，避免松弛迭代中反复回调。</p>
     *
     * @param <T> 与外部基类同种数据条目类型
     */
    protected static final class 锚定项<T> implements HUD让避工具.I让避元素 {
        /** 原始数据条目（子类绘制时取其内容） */
        public final T 数据;
        /** 玩家眼睛到目标的实际距离（格） */
        public final double 距离;
        /** 按距离算出的尺度（语义由子类定义：像素尺寸 / 缩放倍率） */
        public final float 尺度;
        /** 是否被钉在屏幕边缘（视野外且子类开启了钉边缘） */
        public final boolean 在边缘;

        // 锚点 = 投影原点（让避回弹目标）；当前 = 让避后实际绘制位置
        private final float 锚点X;
        private final float 锚点Y;
        private final float 让避半径;
        private float 当前X;
        private float 当前Y;

        private 锚定项(T 数据, float 屏幕X, float 屏幕Y, double 距离, float 尺度, float 让避半径, boolean 在边缘) {
            this.数据 = 数据;
            this.锚点X = 屏幕X;
            this.锚点Y = 屏幕Y;
            this.当前X = 屏幕X;
            this.当前Y = 屏幕Y;
            this.距离 = 距离;
            this.尺度 = 尺度;
            this.让避半径 = 让避半径;
            this.在边缘 = 在边缘;
        }

        /** 最终绘制 X（让避后） */
        public float 屏幕X() {
            return 当前X;
        }

        /** 最终绘制 Y（让避后） */
        public float 屏幕Y() {
            return 当前Y;
        }

        @Override
        public float 获取锚点X() {
            return 锚点X;
        }

        @Override
        public float 获取锚点Y() {
            return 锚点Y;
        }

        @Override
        public float 获取当前X() {
            return 当前X;
        }

        @Override
        public float 获取当前Y() {
            return 当前Y;
        }

        @Override
        public void 设置当前(float x, float y) {
            this.当前X = x;
            this.当前Y = y;
        }

        @Override
        public float 获取半径() {
            return 让避半径;
        }
    }

    // ==================== 模板方法（流程骨架 · 不可重写）====================

    /**
     * 渲染主流程（模板方法）。子类不可重写，只能通过下方抽象 / 钩子方法定制差异点。
     */
    @Override
    public final void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        Minecraft mc = Minecraft.getInstance();

        // 公共守卫：玩家 / 世界 / 隐藏HUD / 投影矩阵
        if (mc.player == null || mc.level == null) return;
        if (mc.options.hideGui) return;
        if (!投影工具.矩阵是否有效()) return;
        // 子类启用守卫（如"有队伍且开了头像""有标记且开了标记HUD"）
        if (!是否启用(mc)) return;

        ResourceLocation 当前维度 = mc.player.level().dimension().location();

        // 收集本帧可见项
        List<锚定项<T>> 待绘制 = new ArrayList<>();
        for (T 数据 : 获取数据源(partialTick)) {
            // 维度过滤：不同维度的目标不显示
            if (!获取维度(数据).equals(当前维度)) continue;

            // 算距离（玩家眼睛 → 目标）
            double 距离 = 计算距离(mc, 数据);

            // 子类额外过滤（如队友的遮挡可见性、灾厄的强度阈值）
            if (!通过过滤(mc, 数据, 距离)) continue;

            // 投影到屏幕（目标点 + 头顶偏移）
            投影工具.投影结果 result = 投影工具.投影到屏幕(
                    获取世界X(数据), 获取世界Y(数据) + 获取头顶偏移(), 获取世界Z(数据),
                    screenWidth, screenHeight
            );
            if (result == null) continue;

            float drawX = result.screenX();
            float drawY = result.screenY();
            boolean 在边缘 = false;

            // 视野外处理：钉边缘 或 直接跳过（由子类开关决定）
            if (!result.在视野内()) {
                if (!是否钉边缘()) continue;
                float[] clamped = 投影工具.钉到屏幕边缘(
                        result.screenX(), result.screenY(),
                        result.在摄像机前方(),
                        screenWidth, screenHeight, 屏幕边距()
                );
                drawX = clamped[0];
                drawY = clamped[1];
                在边缘 = true;
            }

            // 按距离算尺度（语义由子类定义）
            float 尺度 = 计算尺度(距离, 在边缘);
            // 让避半径：仅在开启让避时才有意义
            float 半径 = 是否让避() ? 让避半径(数据, 尺度) : 0f;

            待绘制.add(new 锚定项<>(数据, drawX, drawY, 距离, 尺度, 半径, 在边缘));
        }

        if (待绘制.isEmpty()) return;

        // 可选让避：把屏幕上互相重叠的项推开（通用力导向松弛）
        if (是否让避()) {
            HUD让避工具.让避(待绘制);
        }

        // 逐项绘制（交还子类）
        for (锚定项<T> 项 : 待绘制) {
            绘制(graphics, mc, 项);
        }
    }

    /**
     * 计算玩家眼睛到目标的距离（默认实现：眼睛 → 目标基准点）。
     *
     * <p>子类一般无需重写；若距离判定有特殊口径可覆盖。</p>
     */
    protected double 计算距离(Minecraft mc, T 数据) {
        double dx = 获取世界X(数据) - mc.player.getX();
        double dy = 获取世界Y(数据) - mc.player.getEyeY();
        double dz = 获取世界Z(数据) - mc.player.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // ==================== 抽象方法（子类必填）====================

    /** 本帧是否启用本 HUD（各自的启用守卫，如有队伍/有标记 + 对应开关） */
    protected abstract boolean 是否启用(Minecraft mc);

    /**
     * 本帧要遍历的数据源（每个元素是一个目标条目）。
     *
     * @param partialTick 本帧渲染部分刻 [0,1)。数据源若需按帧插值（如队友位置从"tick 级同步点"
     *                    换算成"帧级连续位置"）可用它；不需要插值的子类忽略即可。
     *                    由基类从渲染回调直接下发，子类无需自行去取（{@code getFrameTime} 已被
     *                    时停系统注入改写，语义不同，不可替代此参数）。
     */
    protected abstract Iterable<? extends T> 获取数据源(float partialTick);

    /** 取数据条目所在维度（与当前维度比较做过滤） */
    protected abstract ResourceLocation 获取维度(T 数据);

    /** 取数据条目世界坐标 X */
    protected abstract double 获取世界X(T 数据);

    /** 取数据条目世界坐标 Y（基准点，通常是脚；投影时再加头顶偏移） */
    protected abstract double 获取世界Y(T 数据);

    /** 取数据条目世界坐标 Z */
    protected abstract double 获取世界Z(T 数据);

    /**
     * 按距离算尺度（返回值语义由子类自定义）。
     *
     * @param 距离   玩家眼睛到目标距离
     * @param 在边缘 该项是否被钉在屏幕边缘（子类可对边缘项用固定尺寸）
     * @return 子类定义语义的尺度（像素尺寸 / 缩放倍率）
     */
    protected abstract float 计算尺度(double 距离, boolean 在边缘);

    /** 绘制单个目标项（基类已算好屏幕位置 / 距离 / 尺度，子类只管画） */
    protected abstract void 绘制(GuiGraphics graphics, Minecraft mc, 锚定项<T> 项);

    // ==================== 钩子方法（有默认实现，子类按需重写）====================

    /**
     * 维度过滤后的额外逐项过滤（默认全部通过）。
     *
     * @param 距离 已算好的玩家→目标距离，便于子类做距离相关过滤（如遮挡可见性、阈值）
     * @return true 保留，false 跳过该项
     */
    protected boolean 通过过滤(Minecraft mc, T 数据, double 距离) {
        return true;
    }

    /** 投影时在目标基准点之上抬高的世界高度（默认 1.0，约到头顶） */
    protected double 获取头顶偏移() {
        return 1.0;
    }

    /** 视野外时是否钉到屏幕边缘（默认否，直接不显示） */
    protected boolean 是否钉边缘() {
        return false;
    }

    /** 是否对重叠项做让避（默认否） */
    protected boolean 是否让避() {
        return false;
    }

    /** 钉边缘时的屏幕留白像素（默认 20） */
    protected int 屏幕边距() {
        return 20;
    }

    /**
     * 让避碰撞半径（仅 {@link #是否让避()} 为真时调用）。
     *
     * @param 数据 该项数据
     * @param 尺度 该项已算好的尺度（让避半径通常随尺度放大）
     */
    protected float 让避半径(T 数据, float 尺度) {
        return 8f;
    }
}
