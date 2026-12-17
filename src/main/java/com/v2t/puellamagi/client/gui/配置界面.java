package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.foundation.client.ui.GUI下拉框;
import com.v2t.puellamagi.foundation.client.ui.GUI输入框;
import com.v2t.puellamagi.foundation.client.ui.水晶开关;
import com.v2t.puellamagi.foundation.client.ui.GUI滚动条;
import com.v2t.puellamagi.foundation.client.ui.数值编辑器;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.core.config.配置目录;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.*;

/** 两个配置页共用的列表。控件只持有可见行，过滤、滚动和调整分辨率都不会丢失草稿。 */
abstract class 配置界面 extends 编辑界面 {
    private static final int 行高 = 27, 选项高 = 15;
    private final Screen 父界面;
    protected final List<配置草稿> 全部 = new ArrayList<>();
    private List<配置草稿> 结果 = List.of();
    private final List<AbstractWidget> 行控件 = new ArrayList<>();
    private final GUI滚动条 滚动条 = new GUI滚动条(0, 0, 1);
    private GUI输入框 搜索;
    private 面板布局 面板;
    private static final int 栏高 = 40;
    private Button 保存, 重置, 取消, 返回分类, 切换层级;
    private boolean 高级;
    private List<配置草稿> 当前范围 = List.of();
    private List<配置分类> 分类列表 = List.of();
    private 配置分类 当前分类;
    private int 分类列数, 目录首行;
    private boolean 显示目录;
    private int 左, 顶, 宽, 行数, 控件左, 控件宽;
    protected Component 状态 = Component.empty();
    protected boolean 等待;
    private 下拉 展开;
    private record 下拉(配置草稿 项, Button 按钮, int y) {}

    配置界面(Screen parent, Component title) {
        super(title);
        父界面 = parent;
    }

    static Component 提示(String key, Object... args) {
        return Component.translatable("gui.puellamagi.settings." + key, args);
    }

    protected void 加入规格(配置目录 catalog, Map<String,String> values) {
        for (var item : catalog.全部()) {
            String value = values.get(item.键());
            if (value != null) 全部.add(配置草稿.从规格(item, value));
        }
    }

    protected boolean 分类浏览() { return false; }

    protected abstract void 提交(Map<String,String> changes);

    private void 保存草稿() {
        if (等待 || 全部.stream().anyMatch(row -> !row.合法())) return;
        var changes = new LinkedHashMap<String,String>();
        for (var row : 全部) if (row.已修改()) changes.put(row.键, row.值());
        if (!changes.isEmpty()) 提交(changes);
    }

    @Override protected void init() {
        面板 = 面板布局.配置页(width, height, 行高, 2 * 栏高);
        宽 = 面板.内容宽();
        左 = 面板.内容左();
        行数 = 面板.行数();
        顶 = (height - 行数 * 行高) / 2;
        控件宽 = Math.min(184, 宽 / 2 - 8);
        控件左 = 左 + 宽 - 控件宽 - 54;
        滚动条.位置(左 + 宽 - 6, 顶).尺寸(6, 行数 * 行高).滚动回调(this::重建行);
        String query = 搜索 == null ? "" : 搜索.getValue();
        搜索 = addRenderableWidget(new GUI输入框(font, 左 + 1, 顶 - 23, 宽 - 2, 18, 提示("search")));
        返回分类 = addRenderableWidget(Button.builder(提示("categories"), b -> 打开分类(null))
                .bounds(左, 顶 - 24, 66, 20).build(GUI按钮::new));
        切换层级 = addRenderableWidget(Button.builder(提示("advanced"), b -> {
            高级 = !高级;
            目录首行 = 0;
            滚动条.设置当前行(0);
            刷新();
        }).bounds(左 + 宽 - 58, 顶 - 24, 58, 20).build(GUI按钮::new));
        搜索.启用清空();
        搜索.setMaxLength(100);
        搜索.setValue(query);
        搜索.setResponder(s -> {
            滚动条.设置当前行(0);
            刷新();
        });
        int y = 顶 + 行数 * 行高 + 20;
        重置 = addRenderableWidget(Button.builder(Component.translatable("gui.puellamagi.button.reset_all"), b -> {
            if (当前分类 == null) 当前范围.forEach(row -> row.修改(row.默认));
            else 当前分类.重置();
            重建行();
        }).bounds(左, y, 84, 20).build(GUI按钮::new));

        保存 = addRenderableWidget(Button.builder(Component.translatable("gui.puellamagi.button.save"),
                b -> 保存草稿()).bounds(左 + 宽 - 144, y, 70, 20).build(GUI按钮::new));
        if (分类浏览()) 保存.setTooltip(Tooltip.create(提示("save_all_hint")));
        取消 = addRenderableWidget(Button.builder(Component.translatable("gui.cancel"),
                b -> onClose()).bounds(左 + 宽 - 70, y, 70, 20).build(GUI按钮::new));
        刷新();
    }

    private void 打开分类(配置分类 target) {
        if (显示目录) 目录首行 = 滚动条.获取当前行();
        当前分类 = target;
        搜索.setValue("");
        滚动条.设置当前行(target == null ? 目录首行 : 0);
    }

    protected void 刷新() {
        当前范围 = 高级 ? 全部 : 全部.stream().filter(配置草稿::常用).toList();
        if (分类浏览()) {
            分类列表 = 配置分类.按文件(当前范围);
            if (当前分类 != null) 当前分类 = 分类列表.stream()
                    .filter(group -> group.文件().equals(当前分类.文件())).findFirst().orElse(null);
        }
        切换层级.setMessage(提示(高级 ? "simple" : "advanced"));
        切换层级.active = !等待;
        String query = 搜索.getValue().strip().toLowerCase(Locale.ROOT);
        boolean 详情 = 当前分类 != null;
        显示目录 = 分类浏览() && !详情 && query.isEmpty();
        搜索.setEditable(!等待);
        返回分类.visible = 详情 && !等待;
        int offset = 详情 ? 返回分类.getWidth() + 5 : 0;
        搜索.setX(左 + 1 + offset);
        搜索.setWidth(宽 - 2 - offset - 切换层级.getWidth() - 4);
        搜索.setHint(提示(详情 ? "search_category" : "search"));
        重置.setMessage(!高级 ? 提示("basic_reset") : 详情 ? 提示("reset_category") : Component.translatable("gui.puellamagi.button.reset_all"));
        重置.setTooltip(Tooltip.create(提示(!高级 ? "basic_hint" : 详情 ? "reset_category_hint" : "reset_hint")));
        if (显示目录) {
            分类列数 = Math.clamp((宽 - 9) / 116, 1, 4);
            滚动条.滚动范围(Math.ceilDiv(分类列表.size(), 分类列数), 行数);
        } else {
            var scope = 详情 ? 当前分类.项目() : 当前范围;
            结果 = scope.stream().filter(row -> row.匹配(query)).toList();
            滚动条.滚动范围(结果.size(), 行数);
        }
        重建行();
    }

    private void 构建目录() {
        int cell = (宽 - (分类列表.size() > 行数 * 分类列数 ? 9 : 0) + 4) / 分类列数;
        int first = 滚动条.获取当前行() * 分类列数;
        for (int i = 0; i < 行数 * 分类列数 && first + i < 分类列表.size(); i++) {
            var group = 分类列表.get(first + i);
            long changed = group.已修改数();
            String flag = group.有错误() ? "§c! " : changed > 0 ? "§e* " : "";
            String count = " §7(" + group.项目().size() + ")";
            String label = font.plainSubstrByWidth(group.名称(), cell - 12 - font.width(flag + count));
            var button = 加入(Button.builder(Component.literal(flag + label + count), b -> 打开分类(group))
                    .bounds(左 + i % 分类列数 * cell, 顶 + i / 分类列数 * 行高 + 2, cell - 4, 行高 - 4).build(GUI按钮::new));
            button.setTooltip(Tooltip.create(Component.literal(group.文件() + "\n").append(提示("changed", changed))));
        }
    }

    private <T extends AbstractWidget> T 加入(T widget) {
        行控件.add(widget);
        return addRenderableWidget(widget);
    }

    private void 重建行() {
        展开 = null;
        if (行控件.contains(getFocused())) setFocused(null);
        行控件.forEach(this::removeWidget);
        行控件.clear();
        if (等待) return;
        if (显示目录) {
            构建目录();
            return;
        }
        for (int i = 0; i < 行数 && i + 滚动条.获取当前行() < 结果.size(); i++) {
            var row = 结果.get(i + 滚动条.获取当前行());
            int y = 顶 + i * 行高 + 4;
            var reset = 加入(Button.builder(Component.translatable("gui.puellamagi.button.reset"), b -> {
                row.修改(row.默认);
                重建行();
            }).bounds(控件左 + 控件宽 + 4, y, 40, 19).build(GUI按钮::new));
            reset.setTooltip(Tooltip.create(提示("default", row.文本(row.默认))));
            if (row.是开关) {
                加入(new 水晶开关(控件左 + (控件宽 - 水晶开关.宽) / 2, y, 19, row::开启,
                        () -> Component.literal(row.名称 + " ").append(row.文本(row.值())), row::切换开关));
            } else if (!row.候选.isEmpty()) {
                加入(Button.builder(选项名(row), b -> 切换(row, b)).bounds(控件左, y, 控件宽, 19).build(GUI按钮::new));
            } else if (row.范围 != null) {
                var range = row.范围;
                var editor = 加入(new 数值编辑器(font, 控件左, y, 控件宽, 19, 64, Component.literal(row.名称),
                        row.值(), range.min(), range.max(), Double.parseDouble(row.默认), range.step(),
                        row::可用, row::修改));
                editor.输入.状态(row::合法, row::已修改);
                var hint = Tooltip.create(提示("range", range.min(), range.max()).copy()
                        .append("\n").append(提示("default", row.默认)));
                editor.setTooltip(hint);
                加入(editor.输入).setTooltip(hint);
            } else {
                var box = 加入(new GUI输入框(font, 控件左, y, 控件宽, 19, Component.literal(row.名称)));
                box.setMaxLength(2048);
                box.setValue(row.值());
                box.状态(row::合法, row::已修改);
                box.setResponder(row::修改);
            }
        }
    }

    private Component 选项名(配置草稿 row) {
        return row.文本(row.值()).copy().append(row.候选.size() > 2 ? " ▼" : "");
    }

    private void 切换(配置草稿 row, Button button) {
        if (row.候选.size() <= 2 || row.候选.size() * 选项高 > height / 2) {
            row.修改(row.候选.get((row.候选.indexOf(row.值()) + 1) % row.候选.size()));
            button.setMessage(选项名(row));
        } else {
            int h = row.候选.size() * 选项高;
            int bottom = button.getY() + button.getHeight();
            展开 = new 下拉(row, button, bottom + h > height ? button.getY() - h : bottom);
        }
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        renderTransparentBackground(g);
        int bottom = 顶 + 行数 * 行高;
        界面外观.主面板(g, 面板.x(), 面板.y(), 面板.宽(), 面板.高());
        long dirty = 全部.stream().filter(配置草稿::已修改).count();
        var invalid = 全部.stream().filter(row -> !row.合法()).findFirst();
        保存.active = !等待 && dirty > 0 && invalid.isEmpty();
        重置.active = !等待 && !当前范围.isEmpty();
        取消.active = shouldCloseOnEsc();
        String summary = 显示目录 ? 提示("category_count", 分类列表.size()).getString()
                : 结果.size() + "/" + (当前分类 == null ? 当前范围.size() : 当前分类.项目().size());
        String count = font.plainSubstrByWidth(summary + "   " + 提示("changed", dirty).getString(), 宽 * 2 / 3);
        String heading = title.getString() + (当前分类 == null ? "" : "  ›  " + 当前分类.名称());
        g.drawString(font, font.plainSubstrByWidth(heading, 宽 - font.width(count) - 6), 左, 顶 - 39, 0xFFFFFF);
        g.drawString(font, count, 左 + 宽 - font.width(count), 顶 - 39, 0xA7C4FF);
        var message = invalid.map(row -> 提示("invalid", row.分组 + " / " + row.名称)).orElse(状态);
        g.drawString(font, font.plainSubstrByWidth(message.getString(), 宽), 左, bottom + 6,
                invalid.isPresent() ? 0xFF7777 : 0xFFDA92);
        if (等待) return;
        if (显示目录) {
            滚动条.绘制(g, mx, my);
            return;
        }
        if (结果.isEmpty() && !全部.isEmpty()) g.drawCenteredString(font, 提示("empty"), width / 2, height / 2, 0xCCCCCC);
        for (int i = 0; i < 行数 && i + 滚动条.获取当前行() < 结果.size(); i++) {
            var row = 结果.get(i + 滚动条.获取当前行());
            int y = 顶 + i * 行高;
            int labelWidth = 控件左 - 左 - 8;
            g.fill(左, y, 左 + 宽 - 9, y + 行高 - 1, i % 2 == 0 ? 0x80362946 : 0x60221932);
            boolean showGroup = 当前分类 == null && (分类浏览() || 高级);
            if (showGroup) g.drawString(font, font.plainSubstrByWidth(row.分组, labelWidth), 左 + 4, y + 3, 0x99ACCF, false);
            g.drawString(font, font.plainSubstrByWidth(row.名称, labelWidth), 左 + 4, y + (showGroup ? 15 : 9),
                    !row.合法() ? 0xFF6666 : row.已修改() ? 0xFFDC87 : 0xFFFFFF, false);
            if (展开 == null && mx >= 左 && mx < 控件左 && my >= y && my < y + 行高) {
                var help = Component.literal(row.名称 + "\n" + (高级 ? row.键 + "\n" : ""))
                        .append(提示("default", row.文本(row.默认))).append("\n" + row.说明);
                setTooltipForNextRenderPass(font.split(help, Math.min(width - 30, 320)));
            }
        }
        滚动条.绘制(g, mx, my);
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        if (展开 != null) {
            var row = 展开.项;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            GUI下拉框.绘制展开层(g, font, 控件左, 展开.y, 控件宽, 选项高,
                    row.候选.stream().map(row::文本).toList(), row.候选.indexOf(row.值()), x, y);
            g.pose().popPose();
        }
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (展开 != null) {
            var row = 展开.项;
            int index = GUI下拉框.命中选项((int)x, (int)y, 控件左, 展开.y, 控件宽, 选项高, row.候选.size());
            if (index >= 0 && button == 0) {
                row.修改(row.候选.get(index));
                展开.按钮.setMessage(选项名(row));
            }
            展开 = null;
            return true;
        }
        if (!等待 && 滚动条.mouseClicked(x, y, button)) return true;
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        展开 = null;
        if (super.mouseScrolled(x, y, dx, dy)) return true;
        return !等待 && 滚动条.mouseScrolled(x, y, dx, dy,
                滚动条.坐标在滚动区域内(x, y, 左, 顶, 宽, 行数 * 行高));
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return 滚动条.mouseDragged(x,y,button,dx,dy) || super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        return 滚动条.mouseReleased(x,y,button) || super.mouseReleased(x,y,button);
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE && 展开 != null) {
            展开 = null;
            return true;
        }
        if (结束编辑(key, scan, mods)) return true;
        if (!等待 && 分类浏览() && key == GLFW.GLFW_KEY_ESCAPE && !显示目录) {
            if (!搜索.getValue().isBlank()) 搜索.setValue("");
            else 打开分类(null);
            return true;
        }
        if (hasControlDown() && key == GLFW.GLFW_KEY_F) {
            setFocused(搜索);
            搜索.moveCursorToEnd(false);
            搜索.setHighlightPos(0);
            return true;
        }
        if (!等待 && (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN)) {
            滚动条.设置当前行(滚动条.获取当前行() + (key == GLFW.GLFW_KEY_PAGE_UP ? -行数 : 行数));
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean shouldCloseOnEsc() { return !等待 || 全部.isEmpty(); }
    @Override public void onClose() { minecraft.setScreen(父界面); }
    @Override public boolean isPauseScreen() { return false; }
}
