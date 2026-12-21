package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.client.keybind.按键绑定;
import com.v2t.puellamagi.core.network.packets.c2s.武器交换请求包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.client.ui.拖拽上下文;
import com.v2t.puellamagi.foundation.client.ui.物品槽位内容;
import com.v2t.puellamagi.foundation.client.ui.自适应界面;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.skill.技能武器;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** K 面板的独立武器页。拖动只改变预览，松到有效的另一端才请求服务端交换。 */
final class 技能武器页 extends 自适应界面 {
    private static final int 宽 = 260, 高 = 186, 金 = 0xE9C598, 白 = 0xEFE2F8, 淡 = 0xC2ADC9;
    private static final int 格宽 = 23, 间距 = 25, 列数 = Inventory.getSelectionSize(), 左 = (宽 - 列数 * 间距 + 2) / 2, 顶 = 67;
    private static final int 武器顶 = 15, 武器宽 = 34, 返回左 = 宽 - 左 - 40;
    private static final int 主槽 = -1, 界外 = -2;
    private final 拖拽上下文<物品槽位内容> 拖拽 = new 拖拽上下文<>();
    private final Screen 上页;
    private ItemStack 提示物品 = ItemStack.EMPTY;
    private boolean 提示进度;

    private static Component 文(String 键) { return Component.translatable("gui.puellamagi.weapon." + 键); }
    private static ItemStack 当前() {
        var 玩家 = Minecraft.getInstance().player;
        return 玩家 == null ? ItemStack.EMPTY : 玩家.getData(模组附件.技能武器).当前();
    }
    private static boolean 内(double x, double y, int 左, int 顶, int 宽, int 高) {
        return x >= 左 && y >= 顶 && x < 左 + 宽 && y < 顶 + 高;
    }

    record 入口(int 右, int 顶, int 大小) {
        private int 左() { return 右 - 大小 - 43; }
        boolean 命中(int x, int y) { return 内(x, y, 左(), 顶, 右 - 左(), 大小); }
        void 绘制(GuiGraphics g, Font 字, int x, int y) {
            boolean 亮 = 命中(x, y);
            var 件 = 当前();
            g.drawCenteredString(字, 文("slot"), 左() + 19, 顶 + (件.isEmpty() ? 8 : 4), 亮 ? 白 : 金);
            if (!件.isEmpty()) 进度(g, 左() + 4, 顶 + 大小 - 7, 30);
            槽(g, 字, 件, 右 - 大小, 顶, 大小, 亮, true);
        }
    }

    技能武器页(Screen 上页) {
        super(文("title"), 宽, 高);
        this.上页 = 上页;
    }

    @Override protected float 画幅占比() { return .8f; }

    private static void 进度(GuiGraphics g, int x, int y, int 长度) {
        var 玩家 = Minecraft.getInstance().player;
        if (玩家 == null) return;
        float 比例 = 玩家.getData(模组附件.武器进度) / (float)技能武器.满格;
        int 已亮 = Math.round(长度 * 比例);
        g.fill(x, y, x + 长度, y + 2, 0xFF49354F);
        if (已亮 > 0) {
            g.fill(x, y, x + 已亮, y + 2, 0xFFA485BA);
            g.fill(x, y, x + 已亮, y + 1, 0xFFFFDA9C);
            界面外观.方案标记(g, x + 已亮, y, 0, 0xFFFFE6BA);
        }
    }

    private static void 槽(GuiGraphics g, Font 字, ItemStack 栈, int x, int y, int 边, boolean 亮, boolean 主槽) {
        界面外观.槽位(g, x, y, 边, 亮, 主槽 && !栈.isEmpty(), 1);
        if (栈.isEmpty()) {
            if (主槽) g.drawCenteredString(字, "+", x + 边 / 2, y + (边 - 字.lineHeight) / 2, 亮 ? 白 : 金);
            return;
        }
        int 尺寸 = 主槽 ? 边 - 8 : 16;
        new 物品槽位内容(栈).绘制(g, x + (边 - 尺寸) / 2, y + (边 - 尺寸) / 2, 尺寸);
    }

    private static int 格左(int i) { return 左 + i % 列数 * 间距; }
    private static int 格顶(int i) { return 顶 + (i < 列数 ? 3 * 间距 + 5 : (i / 列数 - 1) * 间距); }

    private int 落点(double x, double y) {
        if (内(x, y, 左, 武器顶, 武器宽, 武器宽)) return 主槽;
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++)
            if (内(x, y, 格左(i), 格顶(i), 格宽, 格宽)) return i;
        return 界外;
    }

    private ItemStack 物品(int 格) {
        return 格 == 主槽 ? 当前() : minecraft.player.getInventory().getItem(格);
    }

    /** 武器和背包必须各占一端，背包内部不在此处整理。 */
    private int 交换格(int 来源, int 目标) {
        if (目标 == 界外 || 来源 == 界外 || (来源 == 主槽) == (目标 == 主槽)) return 界外;
        int 格 = 来源 == 主槽 ? 目标 : 来源;
        return 技能武器.可交换(当前(), 物品(格)) ? 格 : 界外;
    }

    private void 校验来源() {
        var 内容 = 拖拽.获取拖拽内容();
        if (内容 != null && !ItemStack.matches(内容.物品(), 物品(拖拽.获取来源索引()))) 拖拽.取消();
    }

    @Override protected void 绘制页面(GuiGraphics g, int mx, int my, float partial) {
        提示物品 = ItemStack.EMPTY;
        提示进度 = false;
        if (minecraft.player == null) return;
        校验来源();
        boolean 拖动 = 拖拽.是否正在拖拽();
        int 来自 = 拖动 ? 拖拽.获取来源索引() : 界外;
        var 背包 = minecraft.player.getInventory();
        var 件 = 当前();
        界面外观.主面板(g, 0, 0, 宽, 高);
        boolean 指向 = 内(mx, my, 左, 武器顶, 武器宽, 武器宽);
        boolean 可落 = 拖动 && 交换格(来自, 主槽) != 界外;
        槽(g, font, 来自 == 主槽 ? ItemStack.EMPTY : 件, 左, 武器顶, 武器宽,
                指向 || 可落, true);
        if (可落) 界面外观.方案标记(g, 左 + 武器宽 / 2, 武器顶 + 武器宽 - 2, 0, 0xFFFFDA9C);
        if (指向) 提示物品 = 件;
        int 字左 = 左 + 武器宽 + 7;
        g.drawString(font, 文("title"), 字左, 16, 金);
        var 名 = 件.isEmpty() ? 文("empty") : 件.getHoverName();
        int 最大宽 = 返回左 - 字左 - 7;
        String 显示名 = 名.getString();
        if (font.width(显示名) > 最大宽)
            显示名 = font.plainSubstrByWidth(显示名, 最大宽 - font.width("…")) + "…";
        g.drawString(font, 显示名, 字左, 28, 件.isEmpty() ? 淡 : 白);
        boolean 返回 = 内(mx, my, 返回左, 16, 40, 17);
        界面外观.按钮(g, 返回左, 16, 40, 17, 返回, false, 1);
        g.drawCenteredString(font, 文("back"), 返回左 + 20, 20, 返回 ? 金 : 白);
        if (!件.isEmpty()) {
            g.drawString(font, 文("progress"), 字左, 40, 淡);
            int 起点 = 字左 + font.width(文("progress")) + 6;
            进度(g, 起点, 44, 宽 - 左 - 起点 - 1);
            提示进度 = 内(mx, my, 字左, 38, 宽 - 左 - 字左, 12);
        }
        String 说明 = 拖动 ? (来自 == 主槽 ? "return" : "equip")
                : 件.isEmpty() ? "select" : 背包.getFreeSlot() < 0 ? "full" : "take";
        var 文本 = 文(说明);
        float 比例 = Math.min(1, (宽 - 2f * 左) / font.width(文本));
        g.pose().pushPose();
        g.pose().translate(宽 / 2f, 54, 0);
        g.pose().scale(比例, 比例, 1);
        g.drawCenteredString(font, 文本, 0, 0, 淡);
        g.pose().popPose();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            int x = 格左(i), y = 格顶(i);
            var 物品 = 背包.getItem(i);
            boolean 可选 = 拖动 ? 交换格(来自, i) != 界外 : 技能武器.可放入(物品);
            boolean 悬停 = 内(mx, my, x, y, 格宽, 格宽);
            槽(g, font, 来自 == i ? ItemStack.EMPTY : 物品, x, y, 格宽, 可选 && 悬停, false);
            if (可选 && !物品.isEmpty() && !悬停) 界面外观.方案标记(g, x + 格宽 / 2, y + 格宽 - 2, 0, 0xFFFFDA9C);
            if (悬停) 提示物品 = 物品;
        }
        if (拖动) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 240);
            拖拽.绘制拖拽(g, mx, my, 19);
            g.pose().popPose();
        }
    }

    // 原版悬浮提示按窗口坐标排版，放在自适应画布退出后绘制，避免靠边时越界。
    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        if (拖拽.是否鼠标按下中()) return;
        if (!提示物品.isEmpty()) g.renderTooltip(minecraft.font, 提示物品, x, y);
        else if (提示进度) g.renderTooltip(font, font.split(文("hint"), Math.min(182, width - 24)), x, y);
    }

    @Override protected boolean 点击页面(double x, double y, int button) {
        if (button == 1) { 拖拽.取消(); return true; }
        if (button != 0 || minecraft.player == null) return false;
        if (内(x, y, 返回左, 16, 40, 17)) { onClose(); return true; }
        int 格 = 落点(x, y);
        if (格 == 界外 || 物品(格).isEmpty() || (格 != 主槽 && !技能武器.可放入(物品(格)))) return false;
        拖拽.开始按下(new 物品槽位内容(物品(格).copy()), 格, x, y);
        return true;
    }

    @Override protected boolean 拖动页面(double x, double y, int button, double dx, double dy) {
        if (button != 0 || !拖拽.是否鼠标按下中()) return false;
        拖拽.更新拖拽(x, y);
        return true;
    }

    @Override protected boolean 松开页面(double x, double y, int button) {
        if (button != 0 || minecraft.player == null || !拖拽.是否鼠标按下中()) return false;
        校验来源();
        拖拽.更新拖拽(x, y);
        int 来源 = 拖拽.获取来源索引();
        if (拖拽.结束拖拽() != 拖拽上下文.松开结果.拖拽完成) return true;
        int 格 = 交换格(来源, 落点(x, y));
        if (格 != 界外) 网络工具.发送到服务端(new 武器交换请求包(格,
                minecraft.player.inventoryMenu.getStateId(), 物品(格).getItem(), 当前().getItem()));
        return true;
    }

    @Override protected void init() {
        super.init();
        拖拽.取消();
    }

    @Override public void removed() { 拖拽.取消(); super.removed(); }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (按键绑定.技能栏编辑键.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override public void onClose() {
        if (拖拽.是否鼠标按下中()) 拖拽.取消();
        else minecraft.setScreen(上页);
    }
    @Override public boolean isPauseScreen() { return false; }
}
