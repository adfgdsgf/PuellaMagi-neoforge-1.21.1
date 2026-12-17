package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.foundation.client.ui.数值编辑器;
import com.v2t.puellamagi.foundation.client.ui.水晶开关;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import net.minecraft.client.gui.components.AbstractWidget;
import java.util.HashMap;
import java.util.Map;
import com.v2t.puellamagi.core.network.packets.c2s.适应出力请求包;
import com.v2t.puellamagi.client.adaptation.客户端适应界面缓存;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.core.network.packets.c2s.适应界面请求包;
import com.v2t.puellamagi.core.network.packets.c2s.探索新解法请求包;
import com.v2t.puellamagi.foundation.client.render.渲染工具;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** 展示个人适应记录，按服务端提供的选项发起探索。 */
public final class 适应界面 extends Screen {
    private static final int 设计宽度 = 1536, 设计高度 = 1024;
    private static final ResourceLocation 背景 = ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "textures/gui/adaptation/background.png");
    private static final int 列表行高 = 70, 行间距 = 14, 成果卡高 = 136, 卡间距 = 14;
    private int 现象滚动, 成果滚动, 选中索引 = -1;
    private boolean 拖动现象条, 拖动成果条;
    private double 拖动起点Y;
    private int 拖动起点值;
    private final Map<ResourceLocation, 出力控件> 控件表 = new HashMap<>();
    private 出力控件 拖动出力;
    private ResourceLocation 显示现象;
    private double 鼠标X, 鼠标Y;

    private record 矩形(int x, int y, int width, int height) {
        int right() { return x + width; }
        int bottom() { return y + height; }
        boolean contains(double px, double py) { return px >= x && px < right() && py >= y && py < bottom(); }
    }
    private record 布局(矩形 左面板, 矩形 右面板, 矩形 左内容, 矩形 左轨道, 矩形 右内容,
                       矩形 右轨道, 矩形 标题, 矩形 分隔线) {}

    public 适应界面() { super(Component.empty()); }

    @Override public void init() {
        super.init();
        现象滚动 = 0;
        成果滚动 = 0;
        选中索引 = -1;
        if (minecraft != null && minecraft.getConnection() != null) {
            网络工具.发送到服务端(new 适应界面请求包(true));
        }
    }

    @Override public void onClose() {
        if (minecraft != null && minecraft.getConnection() != null) {
            网络工具.发送到服务端(new 适应界面请求包(false));
        }
        super.onClose();
    }

    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        super.renderTransparentBackground(gui);
        float scale = Math.min((float) width / 设计宽度, (float) height / 设计高度);
        int left = (width - Math.round(设计宽度 * scale)) / 2;
        int top = (height - Math.round(设计高度 * scale)) / 2;
        gui.pose().pushPose();
        gui.pose().translate(left, top, 0);
        gui.pose().scale(scale, scale, 1.0F);
        gui.blit(背景, 0, 0, 0, 0, 设计宽度, 设计高度, 设计宽度, 设计高度);
        布局 l = 计算布局();
        long 客户端游戏刻 = minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0L;
        List<客户端适应界面缓存.条目> data = 客户端适应界面缓存.获取条目(客户端游戏刻 + (double) partialTick);
        选中索引 = 解析选中索引(data);
        现象滚动 = 限制滚动(现象滚动, data.size(), l.左内容.height, 列表行高, 行间距);
        int resultCount = 当前条目(data).map(e -> e.成果列表().size()).orElse(0);
        成果滚动 = 限制滚动(成果滚动, resultCount, l.右内容.height, 成果卡高, 卡间距);
        绘制阶梯边框(gui, l.左面板);
        绘制阶梯边框(gui, l.右面板);
        gui.enableScissor(left + Math.round(l.左内容.x * scale), top + Math.round(l.左内容.y * scale),
                left + Math.round(l.左内容.right() * scale), top + Math.round(l.左内容.bottom() * scale));
        绘制现象(gui, l, data);
        gui.disableScissor();
        绘制滚动条(gui, l.左轨道, data.size(), l.左内容.height, 列表行高, 行间距, 现象滚动);
        鼠标X = (mouseX - left) / scale;
        鼠标Y = (mouseY - top) / scale;
        var 选中 = 当前条目(data).orElse(null);
        var id = 选中 == null ? null : 选中.现象ID();
        if (!java.util.Objects.equals(id, 显示现象)) {
            控件表.clear();
            显示现象 = id;
            拖动出力 = null;
        }
        绘制详情(gui, l, 选中, left, top, scale);
        gui.pose().popPose();
    }

    private 布局 计算布局() {
        int margin = 112, gap = 32, panelHeight = 800, listWidth = 360;
        int detailWidth = 设计宽度 - margin * 2 - gap - listWidth;
        矩形 left = new 矩形(margin, margin, listWidth, panelHeight);
        矩形 right = new 矩形(left.right() + gap, margin, detailWidth, panelHeight);
        int inner = 42, railWidth = 8, railGap = 20;
        矩形 list = new 矩形(left.x + inner, left.y + 92, left.width - inner * 2 - railWidth - railGap, left.height - 126);
        矩形 listRail = new 矩形(list.right() + railGap, list.y, railWidth, list.height);
        矩形 content = new 矩形(right.x + inner, right.y + 42, right.width - inner * 2 - railWidth - railGap, right.height - 76);
        矩形 rail = new 矩形(content.right() + railGap, content.y + 128, railWidth, content.height - 128);
        矩形 title = new 矩形(content.x, content.y, content.width, 92);
        矩形 divider = new 矩形(title.x, title.bottom() + 16, title.width, 4);
        矩形 result = new 矩形(content.x, divider.bottom() + 24, content.width, content.bottom() - (divider.bottom() + 24));
        return new 布局(left, right, list, listRail, result, rail, title, divider);
    }

    private void 绘制现象(GuiGraphics gui, 布局 l, List<客户端适应界面缓存.条目> data) {
        if (data.isEmpty()) {
            绘制风格文字(gui, Component.translatable("gui.puellamagi.adaptation.empty.discoveries"), l.左内容.x + 8, l.左内容.y, l.左内容.width - 16, l.左内容.height, false);
            return;
        }
        int step = 列表行高 + 行间距;
        for (int i = 0; i < data.size(); i++) {
            int y = l.左内容.y + i * step - 现象滚动;
            if (y + 列表行高 <= l.左内容.y || y >= l.左内容.bottom()) continue;
            绘制细条目(gui, l.左内容.x, y, l.左内容.width, 列表行高, i == 选中索引);
            绘制风格文字(gui, Component.translatable(data.get(i).现象名称键()), l.左内容.x + 10, y + 2, l.左内容.width - 20, 38, i == 选中索引);
            绘制风格文字(gui, Component.translatable("gui.puellamagi.adaptation.level", data.get(i).级别()), l.左内容.x + 10, y + 39, l.左内容.width - 20, 25, false);
        }
    }

    private 矩形 探索按钮(布局 l) {
        int 宽度 = l.标题.width / 3;
        return new 矩形(l.标题.right() - 宽度, l.标题.y + 8, 宽度, l.标题.height - 24);
    }

    private 矩形 批量按钮(布局 l, boolean 可探索) {
        矩形 右侧 = 探索按钮(l);
        int 宽度 = l.标题.width / 5;
        return new 矩形((可探索 ? 右侧.x : 右侧.right()) - 宽度 - 8, 右侧.y, 宽度, 右侧.height);
    }

    private int 批量目标(客户端适应界面缓存.条目 条目) {
        return 条目.状态().已获得成果().stream().allMatch(id -> 条目.状态().出力百分比(id) == 100) ? 0 : 100;
    }

    private 矩形 出力区(布局 l, int y) {
        int 宽度 = l.右内容.width / 3;
        return new 矩形(l.右内容.right() - 宽度 - 12, y + 8, 宽度, 成果卡高 - 16);
    }

    /** 设计坐标映射到项目通用控件。拖动时预览，松手后只提交一次。 */
    private final class 出力控件 {
        private static final int 倍率 = 3, 高 = 20;
        private final ResourceLocation 现象, 成果;
        private final AbstractWidget 控件;
        private int 已确认, 预览;
        private int x, y;

        出力控件(客户端适应界面缓存.条目 条目, 客户端适应界面缓存.成果 词条, int 宽) {
            现象 = 条目.现象ID();
            成果 = 词条.ID();
            已确认 = 预览 = 条目.状态().出力百分比(成果);
            var 名称 = Component.translatable(词条.名称键());
            if (词条.可调()) {
                控件 = new 数值编辑器(font, 0, 0, 宽 / 倍率, 高, 24, 名称, String.valueOf(已确认),
                        0, 100, 100, 1, 值 -> true, 值 -> 预览 = Integer.parseInt(值));
            } else {
                控件 = new 水晶开关(0, 0, 高, () -> 已确认 > 0, () -> 名称, () -> 提交(已确认 > 0 ? 0 : 100));
            }
        }

        void 提交(int 值) {
            if (值 != 已确认) 网络工具.发送到服务端(new 适应出力请求包(现象, 成果, 值));
        }

        void 绘制(GuiGraphics gui, 矩形 区域, int 出力) {
            int 宽 = 控件.getWidth() * 倍率;
            x = 区域.x + (控件 instanceof 水晶开关 ? (区域.width - 宽) / 2 : 0);
            y = 区域.y + (区域.height - 高 * 倍率) / 2;
            已确认 = 出力;
            if (控件 instanceof 数值编辑器 编辑器) {
                if (拖动出力 != this && 预览 != 出力) 编辑器.输入.setValue(Integer.toString(出力));
                绘制风格文字(gui, Component.literal(预览 + "%"), x + 宽, y, 区域.width - 宽, 高 * 倍率, false);
            }
            gui.pose().pushPose();
            gui.pose().translate(x, y, 0);
            gui.pose().scale(倍率, 倍率, 1);
            控件.render(gui, (int) ((鼠标X - x) / 倍率), (int) ((鼠标Y - y) / 倍率), 0);
            gui.pose().popPose();
        }

        boolean 点击(double[] p) {
            if (!控件.mouseClicked((p[0] - x) / 倍率, (p[1] - y) / 倍率, 0)) return false;
            if (控件 instanceof 数值编辑器) 拖动出力 = this;
            return true;
        }

        void 拖动(double[] p) {
            控件.mouseDragged((p[0] - x) / 倍率, (p[1] - y) / 倍率, 0, 0, 0);
        }
    }

    private void 绘制详情(GuiGraphics gui, 布局 l, 客户端适应界面缓存.条目 条目, int screenLeft, int screenTop, float scale) {
        矩形 title = l.标题;
        if (条目 == null) {
            绘制风格文字(gui, Component.translatable("gui.puellamagi.adaptation.title"), title.x, title.y, title.width, 38, true);
            gui.enableScissor(screenLeft + Math.round(l.右内容.x * scale), screenTop + Math.round(l.右内容.y * scale),
                    screenLeft + Math.round(l.右内容.right() * scale), screenTop + Math.round(l.右内容.bottom() * scale));
            绘制风格文字(gui, Component.translatable("gui.puellamagi.adaptation.empty.selection"), l.右内容.x, l.右内容.y, l.右内容.width, l.右内容.height, false);
            gui.disableScissor();
            return;
        }
        if (条目.可探索()) {
            矩形 按钮 = 探索按钮(l);
            界面外观.按钮(gui, 按钮.x, 按钮.y, 按钮.width, 按钮.height, 按钮.contains(鼠标X, 鼠标Y), false, 1);
            绘制风格文字(gui, Component.translatable("gui.puellamagi.adaptation.explore"),
                    按钮.x, 按钮.y, 按钮.width, 按钮.height, true);
            title = new 矩形(title.x, title.y, title.width - 按钮.width, title.height);
        }
        if (!条目.状态().已获得成果().isEmpty()) {
            var 按钮 = 批量按钮(l, 条目.可探索());
            界面外观.按钮(gui, 按钮.x, 按钮.y, 按钮.width, 按钮.height, 按钮.contains(鼠标X, 鼠标Y), false, 1);
            String 键 = 批量目标(条目) == 0 ? "mute_all" : "restore";
            绘制风格文字(gui, Component.translatable("gui.puellamagi.adaptation." + 键),
                    按钮.x, 按钮.y, 按钮.width, 按钮.height, true);
            title = new 矩形(title.x, title.y, 按钮.x - title.x, title.height);
        }
        var state = 条目.状态();
        绘制风格文字(gui, Component.translatable(条目.现象名称键()), title.x, title.y, title.width, title.height, true);
        gui.fill(l.分隔线.x, l.分隔线.y, l.分隔线.right(), l.分隔线.bottom(), 0xFF594020);
        gui.enableScissor(screenLeft + Math.round(l.右内容.x * scale), screenTop + Math.round(l.右内容.y * scale),
                screenLeft + Math.round(l.右内容.right() * scale), screenTop + Math.round(l.右内容.bottom() * scale));
        List<客户端适应界面缓存.成果> results = 条目.成果列表();
        if (results.isEmpty()) {
            绘制风格文字(gui, Component.translatable("gui.puellamagi.adaptation.empty.results"), l.右内容.x, l.右内容.y, l.右内容.width, l.右内容.height, false);
        } else {
            int step = 成果卡高 + 卡间距;
            for (int i = 0; i < results.size(); i++) {
                int y = l.右内容.y + i * step - 成果滚动;
                if (y + 成果卡高 <= l.右内容.y || y >= l.右内容.bottom()) continue;
                var result = results.get(i);
                boolean maxed = result.进度() >= 1.0;
                绘制细条目(gui, l.右内容.x, y, l.右内容.width, 成果卡高, false, maxed);
                var 区域 = 出力区(l, y);
                boolean 可出力 = state.已获得成果().contains(result.ID());
                int 文宽 = (可出力 ? 区域.x : l.右内容.right()) - l.右内容.x - 24;
                if (可出力) {
                    控件表.computeIfAbsent(result.ID(), id -> new 出力控件(条目, result, 区域.width))
                            .绘制(gui, 区域, state.出力百分比(result.ID()));
                }
                绘制风格文字(gui, Component.translatable(result.名称键()), l.右内容.x + 16, y + 6, 文宽, 40, true);
                var 数值 = Component.translatable("gui.puellamagi.adaptation.term_progress", result.轮次(),
                        String.format(java.util.Locale.ROOT, "%.2f", result.百分比()));
                if (result.每刻变化() < 0) 数值.append(" ↓");
                else if (!条目.运行中()) 数值.append(" Ⅱ");
                绘制风格文字(gui, 数值, l.右内容.x + 16, y + 47, 文宽, 36, false);
                Component detail = Component.translatable("gui.puellamagi.adaptation.result_state", result.已启用()
                        ? Component.translatable("gui.puellamagi.adaptation.enabled")
                        : Component.translatable("gui.puellamagi.adaptation.disabled"));
                if (!result.描述键().isBlank()) {
                    Component candidate = Component.translatable(result.描述键());
                    if (!candidate.getString().equals(result.描述键())) detail = candidate;
                }
                绘制风格文字(gui, detail, l.右内容.x + 16, y + 85, 文宽, 40, false);
            }
        }
        gui.disableScissor();
        绘制滚动条(gui, l.右轨道, results.size(), l.右内容.height, 成果卡高, 卡间距, 成果滚动);
    }

    private static int 限制滚动(int value, int count, int viewport, int itemHeight, int gap) {
        int total = Math.max(0, count * (itemHeight + gap) - gap);
        return Math.max(0, Math.min(value, Math.max(0, total - viewport)));
    }

    /** 优先按缓存的现象ID定位；缓存现象不在列表中时退回当前索引并记住结果。 */
    private int 解析选中索引(List<客户端适应界面缓存.条目> data) {
        if (data.isEmpty()) return -1;
        var 记忆 = 客户端适应界面缓存.获取选中现象();
        if (记忆.isPresent()) {
            for (int i = 0; i < data.size(); i++) {
                if (data.get(i).现象ID().equals(记忆.get())) return i;
            }
        }
        int 索引 = Math.max(0, Math.min(选中索引, data.size() - 1));
        客户端适应界面缓存.记录选中现象(data.get(索引).现象ID());
        return 索引;
    }

    private void 选择(List<客户端适应界面缓存.条目> data, int 索引) {
        选中索引 = 索引;
        客户端适应界面缓存.记录选中现象(data.get(索引).现象ID());
    }

    private java.util.Optional<客户端适应界面缓存.条目> 当前条目(List<客户端适应界面缓存.条目> data) {
        return 选中索引 >= 0 && 选中索引 < data.size() ? java.util.Optional.of(data.get(选中索引)) : java.util.Optional.empty();
    }

    private void 绘制滚动条(GuiGraphics gui, 矩形 rail, int count, int viewport, int itemHeight, int gap, int scroll) {
        int total = Math.max(0, count * (itemHeight + gap) - gap);
        if (total <= viewport || viewport <= 0) return;
        gui.fill(rail.x, rail.y, rail.right(), rail.bottom(), 0x704D3821);
        int thumbHeight = Math.max(30, viewport * viewport / total);
        int maxScroll = total - viewport;
        int thumbY = rail.y + (rail.height - thumbHeight) * scroll / maxScroll;
        gui.fill(rail.x + 1, thumbY, rail.right() - 1, thumbY + thumbHeight, 0xFFD0A65C);
    }

    private void 绘制阶梯边框(GuiGraphics gui, 矩形 area) {
        int main = 0xFF68491F, dark = 0xFF463016, inner = 0xFF79582A, shadow = 0x99332316, thick = 10;
        gui.fill(area.x + 28, area.y, area.right() - 28, area.y + thick, main);
        gui.fill(area.x + 28, area.bottom() - thick, area.right() - 28, area.bottom(), main);
        gui.fill(area.x, area.y + 28, area.x + thick, area.bottom() - 28, main);
        gui.fill(area.right() - thick, area.y + 28, area.right(), area.bottom() - 28, main);
        绘制角(gui, area.x, area.y, false, false, main, dark, inner, shadow);
        绘制角(gui, area.right(), area.y, true, false, main, dark, inner, shadow);
        绘制角(gui, area.x, area.bottom(), false, true, main, dark, inner, shadow);
        绘制角(gui, area.right(), area.bottom(), true, true, main, dark, inner, shadow);
    }

    private void 绘制角(GuiGraphics gui, int x, int y, boolean right, boolean bottom, int main, int dark, int inner, int shadow) {
        int sx = right ? -1 : 1, sy = bottom ? -1 : 1;
        填充相对(gui, x, y, sx * 4, sy * 4, sx * 38, sy * 14, dark);
        填充相对(gui, x, y, sx * 4, sy * 4, sx * 14, sy * 38, dark);
        填充相对(gui, x, y, sx * 10, sy * 10, sx * 32, sy * 18, shadow);
        填充相对(gui, x, y, sx * 10, sy * 10, sx * 18, sy * 32, shadow);
        填充相对(gui, x, y, sx * 18, sy * 18, sx * 30, sy * 23, inner);
        填充相对(gui, x, y, sx * 18, sy * 18, sx * 23, sy * 30, inner);
        填充相对(gui, x, y, sx * 4, sy * 4, sx * 20, sy * 9, main);
        填充相对(gui, x, y, sx * 4, sy * 4, sx * 9, sy * 20, main);
    }

    private void 填充相对(GuiGraphics gui, int x, int y, int x1, int y1, int x2, int y2, int color) {
        gui.fill(Math.min(x + x1, x + x2), Math.min(y + y1, y + y2), Math.max(x + x1, x + x2), Math.max(y + y1, y + y2), color);
    }

    private void 绘制风格文字(GuiGraphics gui, Component text, int x, int y, int maxWidth, int boxHeight, boolean emphasis) {
        int textWidth = Math.max(1, font.width(text));
        float target = Math.min(emphasis ? 2.8F : 2.0F, (boxHeight - 6.0F) / Math.max(1, font.lineHeight));
        float scale = Math.max(0.85F, Math.min(target, (maxWidth - 16.0F) / textWidth));
        int drawWidth = Math.round(textWidth * scale), drawHeight = Math.round(font.lineHeight * scale);
        int drawX = x + Math.max(0, (maxWidth - drawWidth) / 2), drawY = y + Math.max(0, (boxHeight - drawHeight) / 2);
        gui.pose().pushPose(); gui.pose().translate(drawX, drawY, 0); gui.pose().scale(scale, scale, 1.0F);
        gui.drawString(font, text, 1, 2, 0xFF24170D, false);
        gui.drawString(font, text, 0, 0, emphasis ? 0xFFE0B56D : 0xFFD0BFA0, emphasis);
        if (emphasis) gui.drawString(font, text, 0, -1, 0xFF8A632E, false);
        gui.pose().popPose();
    }

    private void 绘制细条目(GuiGraphics gui, int x, int y, int w, int h, boolean selected) {
        绘制细条目(gui, x, y, w, h, selected, false);
    }

    private void 绘制细条目(GuiGraphics gui, int x, int y, int w, int h, boolean selected, boolean maxed) {
        if (maxed) {
            渲染工具.绘制边框矩形(gui, x, y, w, h, 0xFFD4AF37, 0x40FFD700, 8);
            gui.fill(x + 2, y + 2, x + w - 2, y + 3, 0x80FFD700);
            gui.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, 0x80FFD700);
        } else {
            渲染工具.绘制边框矩形(gui, x, y, w, h, selected ? 0xFF9A713A : 0xFF624522,
                    selected ? 0x403D2A18 : 0x241E1710, 8);
        }
    }

    private double[] 设计坐标(double mouseX, double mouseY) {
        float scale = Math.min((float) width / 设计宽度, (float) height / 设计高度);
        return new double[]{(mouseX - (width - Math.round(设计宽度 * scale)) / 2.0) / scale,
                (mouseY - (height - Math.round(设计高度 * scale)) / 2.0) / scale};
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double delta) {
        double[] p = 设计坐标(mouseX, mouseY); 布局 l = 计算布局();
        List<客户端适应界面缓存.条目> data = 当前展示条目();
        int direction = -com.v2t.puellamagi.foundation.client.ui.GUI滚动条.滚轮步数(scrollX, delta);
        if (direction == 0) return false;
        if (l.左内容.contains(p[0], p[1]) || l.左轨道.contains(p[0], p[1])) {
            现象滚动 = 限制滚动(现象滚动 + direction * (列表行高 + 行间距), data.size(), l.左内容.height, 列表行高, 行间距);
            return true;
        }
        if (l.右内容.contains(p[0], p[1]) || l.右轨道.contains(p[0], p[1])) {
            int n = 当前条目(data).map(e -> e.成果列表().size()).orElse(0);
            成果滚动 = 限制滚动(成果滚动 + direction * (成果卡高 + 卡间距), n, l.右内容.height, 成果卡高, 卡间距);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, delta);
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        double[] p = 设计坐标(mouseX, mouseY); 布局 l = 计算布局();
        List<客户端适应界面缓存.条目> data = 当前展示条目();
        var 条目 = 当前条目(data).orElse(null);
        if (条目 != null && 条目.现象ID().equals(显示现象) && !条目.状态().已获得成果().isEmpty()) {
            if (批量按钮(l, 条目.可探索()).contains(p[0], p[1])) {
                网络工具.发送到服务端(new 适应出力请求包(条目.现象ID(), null, 批量目标(条目)));
                return true;
            }
            if (l.右内容.contains(p[0], p[1])) {
                int 步长 = 成果卡高 + 卡间距;
                int 索引 = (int) (p[1] - l.右内容.y + 成果滚动) / 步长;
                var 区域 = 出力区(l, l.右内容.y + 索引 * 步长 - 成果滚动);
                if (索引 < 条目.成果列表().size() && 区域.contains(p[0], p[1])) {
                    var 成果 = 条目.成果列表().get(索引);
                    if (!条目.状态().已获得成果().contains(成果.ID())) return false;
                    var 控件 = 控件表.get(成果.ID());
                    return 控件 != null && 控件.点击(p);
                }
            }
        }
        if (探索按钮(l).contains(p[0], p[1]) && 请求探索(data)) return true;
        if (l.左轨道.contains(p[0], p[1]) && 是否可滚动(data.size(), l.左内容.height, 列表行高, 行间距)) {
            拖动现象条 = true; 拖动起点Y = p[1]; 拖动起点值 = 现象滚动; 现象滚动 = 轨道滚动(p[1], l.左轨道, data.size(), l.左内容.height, 列表行高, 行间距); return true;
        }
        int n = 当前条目(data).map(e -> e.成果列表().size()).orElse(0);
        if (l.右轨道.contains(p[0], p[1]) && 是否可滚动(n, l.右内容.height, 成果卡高, 卡间距)) {
            拖动成果条 = true; 拖动起点Y = p[1]; 拖动起点值 = 成果滚动; 成果滚动 = 轨道滚动(p[1], l.右轨道, n, l.右内容.height, 成果卡高, 卡间距); return true;
        }
        if (l.左内容.contains(p[0], p[1])) {
            int offsetInRow = (int) (p[1] - l.左内容.y + 现象滚动) % (列表行高 + 行间距);
            int index = (int) ((p[1] - l.左内容.y + 现象滚动) / (列表行高 + 行间距));
            if (offsetInRow < 列表行高 && index >= 0 && index < data.size()) {
                选择(data, index); 成果滚动 = 0; return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static boolean 是否可滚动(int count, int viewport, int itemHeight, int gap) {
        return Math.max(0, count * (itemHeight + gap) - gap) > viewport;
    }
    private static int 轨道滚动(double y, 矩形 rail, int count, int viewport, int itemHeight, int gap) {
        int total = Math.max(0, count * (itemHeight + gap) - gap), max = Math.max(0, total - viewport);
        if (max == 0) return 0;
        int thumb = Math.max(30, viewport * viewport / total);
        int travel = rail.height - thumb;
        return travel <= 0 ? 0 : (int) Math.round(Math.max(0, Math.min(1, (y - rail.y - thumb / 2.0) / travel)) * max);
    }
    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && 拖动出力 != null) {
            拖动出力.拖动(设计坐标(mouseX, mouseY));
            return true;
        }
        if (button != 0 || (!拖动现象条 && !拖动成果条)) return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        double y = 设计坐标(mouseX, mouseY)[1]; 布局 l = 计算布局(); double delta = y - 拖动起点Y;
        List<客户端适应界面缓存.条目> data = 当前展示条目();
        if (拖动现象条) 现象滚动 = 限制滚动(拖动起点值 + (int) Math.round(delta / Math.max(1, l.左轨道.height - Math.max(30, l.左内容.height * l.左内容.height / Math.max(1, data.size() * (列表行高 + 行间距) - 行间距))) * 最大滚动(data.size(), l.左内容.height, 列表行高, 行间距)), data.size(), l.左内容.height, 列表行高, 行间距);
        if (拖动成果条) {
            int n = 当前条目(data).map(e -> e.成果列表().size()).orElse(0);
            int total = Math.max(1, n * (成果卡高 + 卡间距) - 卡间距);
            int thumb = Math.max(30, l.右内容.height * l.右内容.height / total);
            成果滚动 = 限制滚动(拖动起点值 + (int) Math.round(delta / Math.max(1, l.右轨道.height - thumb) * 最大滚动(n, l.右内容.height, 成果卡高, 卡间距)), n, l.右内容.height, 成果卡高, 卡间距);
        }
        return true;
    }
    private static int 最大滚动(int count, int viewport, int height, int gap) { return Math.max(0, Math.max(0, count * (height + gap) - gap) - viewport); }
    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && 拖动出力 != null) {
            拖动出力.控件.mouseReleased(0, 0, button);
            拖动出力.提交(拖动出力.预览);
            拖动出力 = null;
            return true;
        }
        if (button == 0 && (拖动现象条 || 拖动成果条)) { 拖动现象条 = false; 拖动成果条 = false; return true; }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private List<客户端适应界面缓存.条目> 当前展示条目() {
        long 客户端游戏刻 = minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0L;
        return 客户端适应界面缓存.获取条目(客户端游戏刻);
    }

    private boolean 请求探索(List<客户端适应界面缓存.条目> data) {
        var 选中 = 当前条目(data).orElse(null);
        if (选中 == null || !选中.现象ID().equals(显示现象) || !选中.可探索()) return false;
        网络工具.发送到服务端(new 探索新解法请求包(选中.现象ID(), 选中.状态().已完成总轮数()));
        return true;
    }

    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_H) { onClose(); return true; }
        List<客户端适应界面缓存.条目> data = 当前展示条目();
        if (!data.isEmpty() && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN)) {
            int direction = key == GLFW.GLFW_KEY_UP ? -1 : 1;
            选择(data, Math.max(0, Math.min(data.size() - 1, (选中索引 < 0 ? 0 : 选中索引) + direction)));
            int step = 列表行高 + 行间距; 布局 l = 计算布局();
            int rowTop = 选中索引 * step, rowBottom = rowTop + 列表行高;
            if (rowTop < 现象滚动) 现象滚动 = rowTop;
            if (rowBottom > 现象滚动 + l.左内容.height) 现象滚动 = rowBottom - l.左内容.height;
            成果滚动 = 0; return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }
    @Override public boolean isPauseScreen() { return false; }
}
