// 文件路径: src/main/java/com/v2t/puellamagi/client/gui/技能栏HUD.java

package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.foundation.client.ui.界面字体;
import com.v2t.puellamagi.client.heartseed.workspace.魔力开发空间;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.foundation.client.hud.HUD布局数据;
import com.v2t.puellamagi.foundation.client.hud.I可编辑HUD;
import com.v2t.puellamagi.client.gui.component.技能槽绘制;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.客户端状态管理;
import com.v2t.puellamagi.system.skill.技能槽位数据;
import com.v2t.puellamagi.system.skill.技能预设;
import com.v2t.puellamagi.foundation.data.本地化工具;
import com.v2t.puellamagi.foundation.client.render.渲染工具;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/**
 * 技能栏HUD覆盖层
 *
 * 使用HUD布局数据统一管理位置、方向、缩放
 * 默认位置随当前槽位数量和方向居中，用户偏移由 HUD 布局保存
 */
public class 技能栏HUD implements LayeredDraw.Layer, I可编辑HUD {

    public static final 技能栏HUD INSTANCE = new 技能栏HUD();

    private static final String HUD_ID = "skill_bar";
    private static final int 槽位大小 = 常量.默认槽位大小;
    private static final int 槽位间距 = 2;

    // 使用动态默认位置计算器：屏幕底部居中
    private final HUD布局数据 布局 = new HUD布局数据(HUD_ID,
            (screenW, screenH) -> {
                var 尺寸 = 获取尺寸();
                // 原版生命、护甲和物品提示使用原版 GUI 单位。
                return new int[]{(screenW-尺寸[0])/2, screenH-尺寸[1]-80};
            },
            true, true,
            0.5f, 2.0f, 1.5f
    );

    // 折叠动画
    private float 折叠进度 = 0f;
    private static final float 动画速度 = 0.25f;

    // 预设名称显示
    private int 当前预设索引缓存 = -1;
    private long 预设切换时间戳 = 0;
    private static final long 预设名称显示毫秒 = 3000;
    private static final long 预设名称淡出毫秒 = 500;

    // 编辑模式
    private boolean 编辑模式 = false;

    // 当前渲染位置和尺寸
    private int 渲染X, 渲染Y, 渲染宽度, 渲染高度;

    private 技能栏HUD() {}

    private record 槽列(int 数量, int 大小, int 间距, boolean 横向, float 倍率) {
        int[] 尺寸() {
            int 长度 = 数量*大小 + Math.max(0,数量-1)*间距;
            return 横向 ? new int[]{长度,大小} : new int[]{大小,长度};
        }
    }

    private 槽列 排列(int 数量) {
        float 倍率 = 布局.显示倍率();
        return new 槽列(数量,Math.max(1,Math.round(槽位大小*倍率)),Math.round(槽位间距*倍率),
                布局.获取方向()==HUD方向.横向,倍率);
    }

    // ==================== I可编辑HUD 实现 ====================

    @Override
    public String 获取HUD标识() {
        return HUD_ID;
    }

    @Override
    public Component 获取显示名称() {
        return 本地化工具.GUI("hud.skill_bar");
    }

    @Override
    public boolean 当前是否显示(Player player) {
        return 玩家能力.是否已变身(player) || 编辑模式;
    }

    @Override
    public int[] 获取当前位置() {
        int[] 尺寸 = 获取尺寸();
        return 布局.限制在屏幕内(布局.获取X(), 布局.获取Y(), 尺寸[0], 尺寸[1]);
    }

    @Override
    public void 设置位置(int x, int y) {
        布局.设置位置(x, y);
    }

    @Override
    public int[] 获取默认位置() {
        return 布局.获取默认位置();
    }

    @Override
    public int[] 获取尺寸() {
        var 玩家 = Minecraft.getInstance().player;
        int 数量 = 玩家==null ? 常量.默认技能槽位数 : 玩家能力.获取技能能力(玩家)
                .map(cap -> cap.获取当前预设().获取槽位数量()).orElse(常量.默认技能槽位数);
        return 排列(数量).尺寸();
    }

    @Override
    public boolean 支持方向切换() {
        return true;
    }

    @Override
    public HUD方向 获取方向() {
        return 布局.获取方向();
    }

    @Override
    public void 设置方向(HUD方向 direction) {
        布局.设置方向(direction);
    }

    @Override
    public boolean 支持缩放() {
        return true;
    }

    @Override
    public float 获取缩放() {
        return 布局.获取缩放();
    }

    @Override
    public void 设置缩放(float scale) {
        布局.设置缩放(scale);
    }

    @Override
    public float 获取最小缩放() {
        return 布局.获取最小缩放();
    }

    @Override
    public float 获取最大缩放() {
        return 布局.获取最大缩放();
    }

    @Override
    public void 进入编辑模式() {
        编辑模式 = true;
        布局.开始编辑();
    }

    @Override
    public void 退出编辑模式(boolean save) {
        if (save) {
            布局.保存编辑();
        } else {
            布局.取消编辑();
        }
        编辑模式 = false;
    }

    @Override
    public boolean 是否编辑模式() {
        return 编辑模式;
    }

    @Override
    public void 重置为默认() {
        布局.重置为默认();
    }

    @Override
    public boolean 坐标在HUD上(double x, double y) {
        return x >= 渲染X && x <= 渲染X + 渲染宽度
                && y >= 渲染Y && y <= 渲染Y + 渲染高度;
    }

    @Override
    public void 绘制编辑边框(GuiGraphics graphics, boolean selected) {
        int color = selected ? 渲染工具.颜色_金色 : 0xFFFFFF00;
        渲染工具.绘制边框矩形(graphics, 渲染X - 3, 渲染Y - 3,渲染宽度 + 6, 渲染高度 + 6, color,0, 2);
    }

    // ==================== 旧接口兼容 ====================

    public void 触发预设显示() {
        预设切换时间戳 = System.currentTimeMillis();
    }

    // ==================== 渲染 ====================

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        int screenWidth = graphics.guiWidth();
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;

        if (player == null) return;
        if (mc.options.hideGui && !编辑模式) return;
        if (!编辑模式 && (!玩家能力.是否已变身(player) || 魔力开发空间.操纵中())) return;

        if (!编辑模式) com.v2t.puellamagi.client.input.方案选择.绘制(graphics,player);
        更新折叠动画();
        if (折叠进度 > 0.99f && !编辑模式) return;

        // 获取预设信息
        var cap = 玩家能力.获取技能能力(player).orElse(null);
        if (cap==null && !编辑模式) return;
        var currentPreset = cap==null ? null : cap.获取当前预设();
        if (!编辑模式 && cap.获取当前预设索引()!=当前预设索引缓存) {
            当前预设索引缓存 = cap.获取当前预设索引();
            触发预设显示();
        }
        var 列 = 排列(currentPreset==null ? 常量.默认技能槽位数 : currentPreset.获取槽位数量());
        int[] 尺寸 = 列.尺寸();
        渲染宽度 = 尺寸[0];
        渲染高度 = 尺寸[1];

        // 使用布局位置，限制在屏幕内
        int[] clamped = 布局.限制在屏幕内(布局.获取X(), 布局.获取Y(), 渲染宽度, 渲染高度);
        渲染X = clamped[0];
        渲染Y = clamped[1];

        float alpha = 编辑模式 ? 1f : (1f - 折叠进度);

        // 绘制技能栏
        绘制技能栏(graphics, 界面字体.获取(), player, currentPreset, 渲染X, 渲染Y, 列.数量(), 列.大小(), 列.间距(),
                列.横向(), 列.倍率(), alpha, screenWidth);
    }

    private void 更新折叠动画() {
        if (编辑模式) {
            折叠进度 = 0f;
            return;
        }
        boolean shouldCollapse = 客户端状态管理.技能栏是否折叠();
        float target = shouldCollapse ? 1f : 0f;
        折叠进度 = 渲染工具.动画插值(折叠进度, target, 动画速度);
    }

    private void 绘制技能栏(GuiGraphics graphics, Font font, Player player,
                            技能预设 preset, int startX, int startY, int slotCount,
                            int slotSize, int gap, boolean horizontal,
                            float scale, float alpha, int screenWidth) {

        for (int i = 0; i < slotCount; i++) {
            int slotX = horizontal ? startX + i * (slotSize + gap) : startX;
            int slotY = horizontal ? startY : startY + i * (slotSize + gap);

            技能槽位数据 slotData = null;
            if (preset != null && i < preset.获取槽位数量()) {
                slotData = preset.获取槽位(i);
            }

            技能槽绘制.绘制(graphics, font, player, slotData, slotX, slotY,
                    slotSize, i, scale, alpha);
        }

        if (!编辑模式) {
            绘制预设名称(graphics, font, startX, startY, slotCount,
                    slotSize, gap, horizontal, scale, alpha, screenWidth);
        }
    }

    private void 绘制预设名称(GuiGraphics graphics, Font font,int startX, int startY, int slotCount,
                              int slotSize, int gap, boolean horizontal,
                              float scale, float baseAlpha, int screenWidth) {
        long elapsed = System.currentTimeMillis() - 预设切换时间戳;
        if (elapsed > 预设名称显示毫秒 + 预设名称淡出毫秒) return;

        float fadeAlpha = 1f;
        if (elapsed > 预设名称显示毫秒) {
            long fadeElapsed = elapsed - 预设名称显示毫秒;
            fadeAlpha = 1f - (float) fadeElapsed / 预设名称淡出毫秒;
        }

        float finalAlpha = baseAlpha * fadeAlpha;
        if (finalAlpha <= 0.01f) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        String presetName = 玩家能力.获取技能能力(mc.player)
                .map(cap -> cap.获取当前预设().获取名称())
                .orElse("预设");

        int barWidth = horizontal
                ? slotCount * slotSize + (slotCount - 1) * gap
                : slotSize;

        graphics.pose().pushPose();
        graphics.pose().scale(scale, scale,1.0f);

        int available = (int)(screenWidth / scale) - 2;
        int maxTextWidth = Math.min(available, (int)(Math.max(barWidth, 80) / scale));
        if (font.width(presetName) > maxTextWidth) {
            presetName = font.plainSubstrByWidth(presetName, maxTextWidth - font.width("…")) + "…";
        }
        int textWidth = font.width(presetName);
        int scaledTextX = (int)((startX + barWidth / 2) / scale);
        int scaledTextY = (int)((startY - 4) / scale) - font.lineHeight;
        if (scaledTextY < 0) {
            int barHeight = horizontal ? slotSize : slotCount * slotSize + (slotCount - 1) * gap;
            scaledTextY = Math.min((int)((startY + barHeight + 4) / scale),
                    (int)(mc.getWindow().getGuiScaledHeight() / scale) - font.lineHeight - 1);
        }

        int textColor = 渲染工具.调整透明度(渲染工具.颜色_白色, finalAlpha);
        int shadowColor = 渲染工具.调整透明度(渲染工具.颜色_文字阴影, finalAlpha);

        int drawX = Math.clamp(scaledTextX - textWidth / 2, 0, Math.max(0, available - textWidth));
        graphics.drawString(font, presetName, drawX + 1, scaledTextY + 1, shadowColor, false);
        graphics.drawString(font, presetName, drawX, scaledTextY, textColor, false);

        graphics.pose().popPose();
    }
}
