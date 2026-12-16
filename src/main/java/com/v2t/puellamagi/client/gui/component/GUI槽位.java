// 文件路径: src/main/java/com/v2t/puellamagi/client/gui/component/GUI槽位.java

package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.util.渲染工具;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

/**
 * 可复用的GUI槽位组件
 */
public class GUI槽位 {

    // ==================== 配置 ====================

    private int x, y;
    private int 尺寸;
    private final int 索引;

    @Nullable
    private I槽位内容 内容;

    @Nullable
    private String 快捷键文字;

    // ==================== 状态 ====================

    private boolean 悬停中 = false;
    private boolean 选中 = false;
    private boolean 拖拽悬停 = false;
    private boolean 禁用 = false;

    // ==================== 构造器 ====================

    public GUI槽位(int 索引) {
        this.索引 = 索引;
        this.尺寸 = 常量.GUI_槽位尺寸;
    }

    // ==================== 配置方法（链式调用） ====================

    public GUI槽位 位置(int x, int y) {
        this.x = x;
        this.y = y;
        return this;
    }

    public GUI槽位 尺寸(int size) {
        this.尺寸 = size;
        return this;
    }

    public GUI槽位 快捷键(@Nullable String keyText) {
        this.快捷键文字 = keyText;
        return this;
    }

    public GUI槽位 禁用(boolean disabled) {
        this.禁用 = disabled;
        return this;
    }

    // ==================== Getter ====================

    public int 获取索引() {
        return 索引;
    }

    @Nullable
    public I槽位内容 获取内容() {
        return 内容;
    }

    public boolean 是否为空() {
        return 内容== null;
    }

    public boolean 是否悬停() {
        return 悬停中;
    }

    // ==================== 状态更新 ====================

    public void 设置内容(@Nullable I槽位内容 content) {
        this.内容 = content;
    }

    public void 设置选中(boolean selected) {
        this.选中 = selected;
    }

    public void 设置拖拽悬停(boolean dragHover) {
        this.拖拽悬停 = dragHover;
    }

    /**
     * 更新悬停状态
     * @return 是否悬停在此槽位上
     */
    public boolean 更新悬停(int mouseX, int mouseY) {
        悬停中 = !禁用 && 包含坐标(mouseX, mouseY);
        return 悬停中;
    }

    // ==================== 渲染 ====================

    public void 绘制(GuiGraphics graphics) {
        界面外观.槽位(graphics, x, y, 尺寸, 悬停中, 选中 || 拖拽悬停, 禁用 ? 0.48f : 1);
        绘制内容(graphics);
        绘制快捷键(graphics);
    }

    private void 绘制内容(GuiGraphics graphics) {
        if (内容 != null) {
            int padding = 界面外观.槽边(尺寸);
            内容.绘制(graphics, x + padding, y + padding, 尺寸 - padding * 2);
        }
    }

    private void 绘制快捷键(GuiGraphics graphics) {
        if (快捷键文字 == null || 快捷键文字.isEmpty()) {
            return;
        }

        var font = net.minecraft.client.Minecraft.getInstance().font;
        界面外观.快捷键(graphics, font, 快捷键文字, x, y, 尺寸, 0xE8D6F3, 0xFF000000);
    }

    // ==================== 交互判断 ====================

    public boolean 包含坐标(double mouseX, double mouseY) {
        return 渲染工具.鼠标在区域内(mouseX, mouseY, x, y, 尺寸, 尺寸);
    }
}
