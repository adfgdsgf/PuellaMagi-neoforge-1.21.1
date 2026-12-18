// 文件路径: src/main/java/com/v2t/puellamagi/client/gui/技能管理界面.java

package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.foundation.client.ui.自适应界面;
import com.v2t.puellamagi.system.heartseed.flow.星图册;
import com.v2t.puellamagi.client.heartseed.星图库界面;
import com.v2t.puellamagi.client.heartseed.workspace.魔力开发空间;
import com.v2t.puellamagi.client.heartseed.魔力构型界面;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.client.heartseed.飞行调配界面;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.client.gui.component.技能面板操作栏;
import com.v2t.puellamagi.client.gui.component.手势视角栏;
import com.v2t.puellamagi.client.animation.手势镜头;
import com.v2t.puellamagi.system.heartseed.weave.丝线技能;
import com.v2t.puellamagi.client.heartseed.环绕画板;
import com.v2t.puellamagi.client.heartseed.丝线开发界面;
import com.v2t.puellamagi.system.heartseed.weave.丝线开发;
import com.v2t.puellamagi.system.heartseed.weave.环绕技能;
import com.v2t.puellamagi.foundation.client.ui.GUI槽位;
import com.v2t.puellamagi.foundation.client.ui.GUI滚动条;
import com.v2t.puellamagi.foundation.client.ui.文本输入对话框;
import com.v2t.puellamagi.foundation.client.ui.拖拽上下文;
import com.v2t.puellamagi.client.gui.component.技能槽位内容;
import com.v2t.puellamagi.client.keybind.按键绑定;
import com.v2t.puellamagi.core.network.packets.c2s.槽位配置请求包;
import com.v2t.puellamagi.core.network.packets.c2s.预设切换请求包;
import com.v2t.puellamagi.core.network.packets.c2s.预设管理请求包;
import com.v2t.puellamagi.system.ability.能力注册表;
import com.v2t.puellamagi.system.skill.技能槽位数据;
import com.v2t.puellamagi.system.skill.技能注册表;
import com.v2t.puellamagi.system.skill.技能预设;
import com.v2t.puellamagi.system.transformation.魔法少女类型注册表;
import com.v2t.puellamagi.foundation.client.render.渲染工具;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.data.本地化工具;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 技能管理界面
 *
 * 预设标签交互：
 * - 左键单击：切换预设
 * - 左键双击：重命名预设
 * - 右键单击：删除预设（需确认）
 * - [+] 按钮：新建预设
 */
public class 技能管理界面 extends 自适应界面 {

    //==================== 尺寸常量 ====================
    private static final int GUI_WIDTH = 276;
    private static final int GUI_HEIGHT = 186;

    // 顶部标签
    private static final int TAB_Y = 面板布局.纵距(GUI_HEIGHT);
    private static final int TAB_WIDTH = 50;
    private static final int TAB_HEIGHT = 18;
    private static final int ADD_BTN_SIZE = 18;
    private static final int MAX_VISIBLE_TABS = 4;

    // 技能网格区域（左侧）
    private static final int GRID_X = 面板布局.横距(GUI_WIDTH);
    private static final int GRID_Y = TAB_Y + TAB_HEIGHT + 4;
    private static final int GRID_COLS = 4;
    private static final int GRID_ROWS = 4;
    private static final int GRID_CELL_SIZE = 22;
    private static final int GRID_GAP = 3;

    // 技能详情区域（右侧）
    private static final int SCROLL_X = GRID_X + GRID_COLS * (GRID_CELL_SIZE + GRID_GAP);
    private static final int SCROLL_WIDTH = 6;
    private static final int DETAIL_X = SCROLL_X + SCROLL_WIDTH + GRID_GAP;
    private static final int DETAIL_Y = GRID_Y;
    private static final int DETAIL_WIDTH = GUI_WIDTH - DETAIL_X - GRID_X;
    private static final int DETAIL_HEIGHT = 95;
    private static final int DETAIL_INSET = 6;

    // 技能槽位区域（底部）
    private static final int SLOTS_X = GRID_X;
    private static final int SLOTS_Y = GRID_Y + GRID_ROWS * (GRID_CELL_SIZE + GRID_GAP) + 15;
    private static final int SLOT_SIZE = 24;
    private static final int SLOT_GAP = 6;

    // 右侧按钮栏
    private static final int SIDE_BTN_WIDTH = 40;
    private static final int SIDE_BTN_HEIGHT = 16;
    private static final int SIDE_BTN_GAP = 3;
    private static final int SIDE_BTN_OFFSET_X = 4;

    // 双击检测
    private static final long 双击间隔毫秒 = 400;

    // ==================== 右侧按钮定义 ====================

    /**
     * 右侧按钮定义
     * 按顺序从上往下排列
     */
    private record 侧边按钮(String 翻译键, Runnable 点击动作) {}

    private List<侧边按钮> 右侧按钮列表;

    // ==================== 状态变量 ====================
    private int guiLeft, guiTop;

    //技能网格槽位
    private final List<GUI槽位> 网格槽位列表 = new ArrayList<>();

    // 底部技能槽位
    private final List<GUI槽位> 装备槽位列表 = new ArrayList<>();

    // 可用技能列表
    private int 已显示阶段;
    private final List<ResourceLocation> 可用技能列表 = new ArrayList<>();

    // 滚动条
    private GUI滚动条 滚动条;

    // 拖拽上下文
    private final 拖拽上下文<技能槽位内容> 拖拽 = new 拖拽上下文<>();

    // 当前拖拽的内容
    @Nullable
    private 技能槽位内容 当前拖拽内容 = null;

    // 拖拽来源追踪
    private enum 拖拽来源类型 { 无, 网格, 装备槽位 }
    private 拖拽来源类型 当前拖拽来源 = 拖拽来源类型.无;
    private int 拖拽来源索引 = -1;

    // 悬停详情显示
    @Nullable
    private 技能槽位内容 悬停的技能, 锁定技能, 最近查看;
    private 技能面板操作栏 操作栏;
    private final java.util.Map<net.neoforged.neoforge.common.ModConfigSpec.EnumValue<
            com.v2t.puellamagi.core.config.客户端配置.手势视角>,手势视角栏> 视角栏缓存=new java.util.IdentityHashMap<>();

    // 双击检测
    private long 上次点击时间 = 0;
    private int 上次点击的标签索引 = -1;

    // 删除确认状态
    private int 待删除的预设索引 = -1;
    private long 删除确认开始时间 = 0;
    private static final long 删除确认超时毫秒 = 3000;

    public 技能管理界面() {
        super(Component.empty(),GUI_WIDTH+SIDE_BTN_OFFSET_X+SIDE_BTN_WIDTH,GUI_HEIGHT);
    }

    // ==================== 初始化 ====================

    @Override
    protected float 画幅占比() { return .8f; }

    @Override protected void init() {
        super.init();

        this.guiLeft = Math.max(0, Math.min((版宽 - GUI_WIDTH) / 2,
                版宽 - GUI_WIDTH - SIDE_BTN_OFFSET_X - SIDE_BTN_WIDTH));
        this.guiTop = (版高 - GUI_HEIGHT) / 2;
        if (操作栏!=null) 操作栏.释放();
        操作栏 = new 技能面板操作栏(guiLeft + DETAIL_X + DETAIL_WIDTH - DETAIL_INSET,
                guiTop + DETAIL_Y + DETAIL_INSET - 2);
        视角栏缓存.clear();
        刷新技能列表();
        初始化滚动条();
        初始化网格槽位();
        初始化装备槽位();
        初始化右侧按钮();
    }

    private 丝线开发 已显示;
    private long 已显示星图;

    @Override public void tick() {
        super.tick();
        var p = minecraft.player;
        if (p == null || 拖拽.是否鼠标按下中()) return;
        var book = 丝线开发.读取(p);
        玩家能力.获取技能能力(p).ifPresent(cap -> {
            var preset = cap.获取当前预设();
            for (var slot : 装备槽位列表) {
                var data = preset.获取槽位(slot.获取索引());
                var content = slot.获取内容();
                if (!java.util.Objects.equals(data==null ? null : data.获取技能ID(),content==null ? null : content.获取ID())) {
                    刷新装备槽位内容();
                    break;
                }
            }
        });
        boolean 阶段变化 = 已显示阶段 != p.getData(com.v2t.puellamagi.core.registry.模组附件.变身能力).获取当前阶段索引();
        boolean 星图变化 = 已显示星图 != 星图册.读取(p).修订();
        if (book == 已显示 && !阶段变化 && !星图变化) return;
        if (阶段变化 || 星图变化 || !book.名册().equals(已显示.名册())) {
            var selected = book.名册().keySet().stream().filter(id -> !已显示.名册().containsKey(id)).findFirst();
            if (星图变化) {
                var 已有 = new java.util.HashSet<>(可用技能列表);
                selected = 星图册.读取(p).名册().keySet().stream().filter(id -> !已有.contains(id)).findFirst();
            }
            刷新技能列表();
            初始化滚动条();
            初始化网格槽位();
            刷新装备槽位内容();
            selected.ifPresent(id -> 锁定技能 = 技能槽位内容.从ID创建(id));
        }
        已显示 = book;
    }

    private void 刷新技能列表() {
        锁定技能 = 最近查看 = null;
        可用技能列表.clear();
        已显示 = 丝线开发.空;

        var player = Minecraft.getInstance().player;
        if (player == null) return;

        已显示阶段 = player.getData(com.v2t.puellamagi.core.registry.模组附件.变身能力).获取当前阶段索引();
        已显示 = 丝线开发.读取(player);
        已显示星图 = 星图册.读取(player).修订();
        可用技能列表.addAll(com.v2t.puellamagi.system.skill.技能条目.可装备(player));
    }

    private void 初始化滚动条() {
        int gridHeight = GRID_ROWS * (GRID_CELL_SIZE + GRID_GAP) - GRID_GAP;
        int scrollBarX = guiLeft + SCROLL_X;
        int scrollBarY = guiTop + GRID_Y;

        int 总行数 = (int) Math.ceil((double) 可用技能列表.size() / GRID_COLS);
        滚动条 = new GUI滚动条(scrollBarX, scrollBarY, gridHeight)
                .宽度(SCROLL_WIDTH)
                .滚动范围(总行数, GRID_ROWS)
                .滚动回调(this::更新网格槽位内容);
    }

    private void 初始化网格槽位() {
        网格槽位列表.clear();

        int gridLeft = guiLeft + GRID_X;
        int gridTop = guiTop + GRID_Y;

        for (int row = 0; row < GRID_ROWS; row++) {
            for (int col = 0; col < GRID_COLS; col++) {
                int index = row * GRID_COLS + col;
                int x = gridLeft + col * (GRID_CELL_SIZE + GRID_GAP);
                int y = gridTop + row * (GRID_CELL_SIZE + GRID_GAP);

                GUI槽位 slot = new GUI槽位(index)
                        .位置(x, y)
                        .尺寸(GRID_CELL_SIZE);

                网格槽位列表.add(slot);
            }
        }

        更新网格槽位内容();
    }

    private void 更新网格槽位内容() {
        int startIndex = 滚动条.获取当前行() * GRID_COLS;

        for (int i = 0; i < 网格槽位列表.size(); i++) {
            GUI槽位 slot = 网格槽位列表.get(i);
            int skillIndex = startIndex + i;

            if (skillIndex < 可用技能列表.size()) {
                ResourceLocation skillId = 可用技能列表.get(skillIndex);
                slot.设置内容(技能槽位内容.从ID创建(skillId));
                slot.禁用(false);
            } else {
                slot.设置内容(null);
                slot.禁用(true);
            }
        }
    }

    private void 初始化装备槽位() {
        装备槽位列表.clear();

        var capOpt = 玩家能力.获取技能能力(Minecraft.getInstance().player);
        if (capOpt.isEmpty()) {
            return;
        }

        技能预设 preset = capOpt.get().获取当前预设();
        int slotsLeft = guiLeft + SLOTS_X;
        int slotsTop = guiTop + SLOTS_Y;

        for (int i = 0; i < preset.获取槽位数量(); i++) {
            int x = slotsLeft + i * (SLOT_SIZE + SLOT_GAP);

            String keyHint = null;
            if (i < 按键绑定.技能键.length) {
                String key = 按键绑定.技能键[i].getTranslatedKeyMessage().getString();
                keyHint = key.length() > 1 ? key.substring(0, 1) : key;
            }

            GUI槽位 slot = new GUI槽位(i)
                    .位置(x, slotsTop)
                    .尺寸(SLOT_SIZE)
                    .快捷键(keyHint);

            技能槽位数据 data = preset.获取槽位(i);
            if (data != null && !data.是否为空()) {
                slot.设置内容(技能槽位内容.从ID创建(data.获取技能ID()));
            }

            装备槽位列表.add(slot);
        }
    }

    private void 刷新装备槽位内容() {
        var capOpt = 玩家能力.获取技能能力(Minecraft.getInstance().player);
        if (capOpt.isEmpty()) {
            return;
        }

        技能预设 preset = capOpt.get().获取当前预设();

        for (int i = 0; i < 装备槽位列表.size() && i < preset.获取槽位数量(); i++) {
            GUI槽位 slot = 装备槽位列表.get(i);
            技能槽位数据 data = preset.获取槽位(i);

            if (data != null && !data.是否为空()) {
                slot.设置内容(技能槽位内容.从ID创建(data.获取技能ID()));
            } else {
                slot.设置内容(null);
            }
        }
    }

    private void 初始化右侧按钮() {
        右侧按钮列表 = new ArrayList<>();

        // 布局按钮
        右侧按钮列表.add(new 侧边按钮("gui.puellamagi.button.edit_layout",
                () -> Minecraft.getInstance().setScreen(new HUD编辑界面(this))));

        // 队伍按钮
        右侧按钮列表.add(new 侧边按钮(
                "gui.puellamagi.team.button.team",
                () -> Minecraft.getInstance().setScreen(new 队伍界面(this))
        ));

        右侧按钮列表.add(new 侧边按钮("gui.puellamagi.style.title",
                () -> Minecraft.getInstance().setScreen(new 变身外观界面(this))));

        // 个人设置按钮（与队伍解耦，人人可用；灾厄相关项按权限在界面内过滤显示）
        右侧按钮列表.add(new 侧边按钮(
                "gui.puellamagi.settings.button",
                () -> Minecraft.getInstance().setScreen(new 个人设置界面(this))
        ));
        右侧按钮列表.add(new 侧边按钮("gui.puellamagi.settings.server",
                () -> Minecraft.getInstance().setScreen(new 服务端设置界面(this))));
    }

    // ==================== 网格区域计算 ====================

    private int 侧栏X() {
        return Math.min(guiLeft + GUI_WIDTH + SIDE_BTN_OFFSET_X, 版宽 - SIDE_BTN_WIDTH);
    }

    private int 获取网格宽度() {
        return GRID_COLS * (GRID_CELL_SIZE + GRID_GAP);
    }

    private int 获取网格高度() {
        return GRID_ROWS * (GRID_CELL_SIZE + GRID_GAP);
    }

    // ==================== 渲染 ====================

    @Override
    protected void 绘制页面(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        更新悬停状态(mouseX, mouseY);
        绘制背景(graphics);
        绘制预设标签(graphics, mouseX, mouseY);
        绘制技能网格(graphics, mouseX, mouseY);
        绘制装备槽位(graphics, mouseX, mouseY);
        绘制技能详情(graphics, mouseX, mouseY);
        绘制右侧按钮栏(graphics, mouseX, mouseY);

        if (拖拽.是否正在拖拽() && 当前拖拽内容 != null) {
            绘制拖拽技能(graphics, mouseX, mouseY);
        }
    }

    private void 绘制背景(GuiGraphics graphics) {
        界面外观.主面板(graphics, guiLeft, guiTop, GUI_WIDTH, GUI_HEIGHT);
    }

    private void 绘制预设标签(GuiGraphics graphics, int mouseX, int mouseY) {
        var capOpt = 玩家能力.获取技能能力(Minecraft.getInstance().player);
        if (capOpt.isEmpty()) {
            return;
        }

        var cap = capOpt.get();
        int presetCount = cap.获取预设数量();
        int currentIndex = cap.获取当前预设索引();

        int startX = guiLeft + GRID_X;
        int y = guiTop + TAB_Y;

        // 绘制预设标签
        int visibleCount = Math.min(presetCount, MAX_VISIBLE_TABS);
        for (int i = 0; i < visibleCount; i++) {
            int x = startX + i * (TAB_WIDTH + 2);
            boolean isActive = (i == currentIndex);
            boolean isHover = mouseX >= x && mouseX< x + TAB_WIDTH
                    && mouseY >= y && mouseY < y + TAB_HEIGHT;
            boolean isPendingDelete = (i == 待删除的预设索引);

            界面外观.按钮(graphics, x, y, TAB_WIDTH, TAB_HEIGHT, isHover || isPendingDelete, isActive, 1);

            // 显示文字
            String displayText;
            int textColor;
            if (isPendingDelete) {
                displayText = "点击删除";
                textColor = 0xFF5555;
            } else {
                String name = cap.获取所有预设().get(i).获取名称();
                if (font.width(name) > TAB_WIDTH - 6) {
                    name = font.plainSubstrByWidth(name, TAB_WIDTH - 6 - font.width("…")) + "…";
                }
                displayText = name;
                textColor = isActive ? 0xFFE1A6 : 0xCCCCCC;
            }
            graphics.drawCenteredString(this.font, displayText, x + TAB_WIDTH / 2, y + 5, textColor);
        }

        // 绘制 [+] 按钮
        if (presetCount < 10) {
            int addBtnX = startX + visibleCount * (TAB_WIDTH + 2);
            boolean isAddHover = mouseX >= addBtnX && mouseX < addBtnX + ADD_BTN_SIZE
                    && mouseY >= y && mouseY < y + ADD_BTN_SIZE;

            界面外观.按钮(graphics, addBtnX, y, ADD_BTN_SIZE, ADD_BTN_SIZE, isAddHover, false, 1);
            graphics.drawCenteredString(this.font, "+", addBtnX + ADD_BTN_SIZE / 2, y + 5, 0xFFFFFF);
        }
    }

    private 侧边按钮 开发按钮() {
        var skill = 显示技能();
        if (skill == null || skill.获取技能() != 丝线技能.INSTANCE) return null;
        var id = skill.获取ID();
        return new 侧边按钮(id.equals(丝线技能.INSTANCE.获取ID()) ? "thread.design.create" : "thread.design.edit",
                () -> minecraft.setScreen(new 丝线开发界面(this,id)));
    }

    private List<侧边按钮> 可见按钮() {
        var entry = 开发按钮();
        if (entry == null) return 右侧按钮列表;
        var result = new ArrayList<>(右侧按钮列表);
        result.add(entry);
        return result;
    }

    private void 绘制右侧按钮栏(GuiGraphics graphics, int mouseX, int mouseY) {
        if (右侧按钮列表 == null) return;

        int baseX = 侧栏X();
        int baseY = guiTop;

        var buttons = 可见按钮();
        for (int i = 0; i < buttons.size(); i++) {
            侧边按钮 btn = buttons.get(i);
            int y = baseY + i * (SIDE_BTN_HEIGHT + SIDE_BTN_GAP);

            boolean isHover = mouseX >= baseX && mouseX < baseX + SIDE_BTN_WIDTH
                    && mouseY >= y && mouseY < y + SIDE_BTN_HEIGHT;

            界面外观.按钮(graphics, baseX, y, SIDE_BTN_WIDTH, SIDE_BTN_HEIGHT, isHover, false, 1);
            Component text = Component.translatable(btn.翻译键());
            GUI按钮.绘制标签(graphics, font, text, baseX, y, SIDE_BTN_WIDTH, SIDE_BTN_HEIGHT, 0xFFFFFF);
        }
    }

    private void 绘制技能网格(GuiGraphics graphics, int mouseX, int mouseY) {
        for (GUI槽位 slot : 网格槽位列表) {
            slot.绘制(graphics);
        }
        滚动条.绘制(graphics, mouseX, mouseY);
    }

    private void 绘制技能详情(GuiGraphics graphics, int mx, int my) {
        int x = guiLeft + DETAIL_X, y = guiTop + DETAIL_Y;
        界面外观.详情(graphics, x, y, DETAIL_WIDTH, DETAIL_HEIGHT);
        var skill = 显示技能();
        if (skill == null) return;

        int inset = DETAIL_INSET, w = DETAIL_WIDTH - 2 * inset;
        int cursor = y + inset, bottom = y + DETAIL_HEIGHT - inset;
        var 入口 = 编辑入口(skill);
        if (!入口.isEmpty()) bottom -= 16;
        for (var 键 : 入口) GUI按钮.绘制(graphics,font,键.x(),键.y(),键.宽(),15,键.名称(),mx,my);
        int titleWidth = w - 操作栏.绘制(graphics, font, skill, mx, my);
        boolean title = true;
        for (Component line : skill.获取详情()) {
            if (line.getString().isBlank()) {
                if (cursor + 4 <= bottom) 界面外观.分隔线(graphics, x + inset, cursor, w);
                cursor += 6;
                continue;
            }
            if (title && font.width(line)>titleWidth) {
                if (GUI按钮.命中检测(mx,my,x+inset,cursor,titleWidth,font.lineHeight))
                    setTooltipForNextRenderPass(line);
                line = Component.literal(font.plainSubstrByWidth(line.getString(),titleWidth-font.width("…"))+"…");
            }
            for (var part : font.split(line, title ? titleWidth : w)) {
                if (cursor + font.lineHeight > bottom) return;
                graphics.drawString(font, part, x + inset, cursor, title ? 0xFFE1A6 : 0xE4D9ED);
                cursor += font.lineHeight + 2;
            }
            if (title) {
                界面外观.分隔线(graphics, x + inset, cursor, w);
                cursor += 6;
                title = false;
            }
        }
    }

    private 技能槽位内容 显示技能() { return 悬停的技能 != null ? 悬停的技能 : 详情目标(); }

    @Nullable private 手势视角栏 取视角栏() {
        var skill=显示技能();
        var config=skill==null ? null : 手势镜头.选项(skill.获取技能());
        return config==null ? null : 视角栏缓存.computeIfAbsent(config,key ->
                new 手势视角栏(guiLeft+DETAIL_X,guiTop+SLOTS_Y-15,DETAIL_WIDTH,config));
    }

    private void 绘制装备槽位(GuiGraphics graphics, int mx, int my) {
        int slotsLeft = guiLeft + SLOTS_X;
        int slotsTop = guiTop + SLOTS_Y;

        Component label = Component.translatable("gui.puellamagi.label.skill_slots");
        graphics.drawString(font, label, slotsLeft, slotsTop - 12, 0xE3BD97);
        int offset = font.width(label) + 6;
        int end = guiLeft + GUI_WIDTH - SLOTS_X;
        var 视角栏=取视角栏();
        if (视角栏!=null) {
            视角栏.绘制(graphics, font, mx, my);
            end = 视角栏.左() - DETAIL_INSET;
        }
        界面外观.分隔线(graphics, slotsLeft + offset, slotsTop - 10, end - slotsLeft - offset);

        for (GUI槽位 slot : 装备槽位列表) {
            slot.设置拖拽悬停(拖拽.是否正在拖拽() && slot.是否悬停());
            slot.绘制(graphics);
        }
    }

    private void 绘制拖拽技能(GuiGraphics graphics, int mouseX, int mouseY) {
        if (当前拖拽内容 == null) {
            return;
        }

        int size = GRID_CELL_SIZE;
        int x = mouseX - size / 2;
        int y = mouseY - size / 2;

        界面外观.槽位(graphics, x, y, size, false, true, 0.7f);

        int edge = 界面外观.槽边(size);
        当前拖拽内容.绘制(graphics, x + edge, y + edge, size - 2 * edge);
    }

    // ==================== 悬停状态更新 ====================

    private void 更新槽位状态(List<GUI槽位> slots, int mouseX, int mouseY) {
        for (var slot : slots) {
            boolean hover = slot.更新悬停(mouseX, mouseY);
            var content = slot.获取内容();
            slot.设置选中(锁定技能 != null && content != null && 锁定技能.获取ID().equals(content.获取ID()));
            if (hover && content instanceof 技能槽位内容 skill) 悬停的技能 = skill;
        }
    }

    private 技能槽位内容 详情目标() {
        return 锁定技能 != null ? 锁定技能 : 最近查看;
    }

    private record 编辑按钮(int x, int y, int 宽, Component 名称, Runnable 打开) {
        boolean 命中(int mx,int my) { return GUI按钮.命中检测(mx,my,x,y,宽,15); }
    }

    private List<编辑按钮> 编辑入口(技能槽位内容 内容) {
        if (内容 == null) return List.of();
        int x=guiLeft+DETAIL_X+DETAIL_INSET, y=guiTop+DETAIL_Y+DETAIL_HEIGHT-DETAIL_INSET-14;
        int w=DETAIL_WIDTH-2*DETAIL_INSET;
        if (内容.获取技能() == 魔力技能.INSTANCE) {
            boolean 图册 = !星图册.读取(minecraft.player).名册().isEmpty();
            int 左=(w-4)/2;
            return List.of(
                    new 编辑按钮(x,y,左,Component.translatable(图册 ? "flow.library" : "flow.edit"),
                            () -> minecraft.setScreen(图册 ? new 星图库界面(this,内容.获取ID()) : new 魔力构型界面(this,星图册.基础()))),
                    new 编辑按钮(x+左+4,y,w-左-4,Component.translatable("mana_space.title"),
                            魔力开发空间::开启));
        }
        if (内容.获取技能() == 基础技能.飞行)
            return List.of(new 编辑按钮(x,y,w,Component.translatable("flight.edit"), () -> minecraft.setScreen(new 飞行调配界面(this))));
        if (内容.获取技能() == 环绕技能.INSTANCE)
            return List.of(new 编辑按钮(x,y,w,Component.translatable("coil.edit"), () -> minecraft.setScreen(new 环绕画板(this))));
        return List.of();
    }

    private void 更新悬停状态(int mouseX, int mouseY) {
        悬停的技能 = null;
        更新槽位状态(网格槽位列表, mouseX, mouseY);
        更新槽位状态(装备槽位列表, mouseX, mouseY);
        if (悬停的技能 != null) 最近查看 = 悬停的技能;

        // 检查删除确认超时
        if (待删除的预设索引 >= 0) {
            if (System.currentTimeMillis() - 删除确认开始时间 > 删除确认超时毫秒) {
                待删除的预设索引 = -1;
            }
        }
    }

    // ==================== 鼠标交互 ====================

    @Override
    protected boolean 点击页面(double mouseX, double mouseY, int button) {
        int mx = (int) mouseX;
        int my = (int) mouseY;

        //滚动条点击
        if (button == 0 && 滚动条.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        // 预设标签区域交互
        if (处理预设标签点击(mx, my, button)) {
            return true;
        }

        if (!拖拽.是否鼠标按下中()) {
            var 视角栏=取视角栏();
            if (button == 0 && 视角栏!=null && 视角栏.点击(mx, my)) return true;
            if (button == 0) for (var 键 : 编辑入口(详情目标())) {
                if (!键.命中(mx,my)) continue;
                键.打开().run();
                return true;
            }
            if (button == 0 && 详情目标() != null && 操作栏.点击(详情目标(), mx, my)) return true;
            if (button == 1) {
                for (var slot : 网格槽位列表) {
                    if (slot.包含坐标(mouseX, mouseY) && slot.获取内容() instanceof 技能槽位内容 content) {
                        锁定技能 = content;
                        操作栏.快捷操作(content,button);
                        return true;
                    }
                }
            }
        }

        // 右键清除装备槽位
        if (button == 1) {
            for (GUI槽位 slot : 装备槽位列表) {
                if (slot.包含坐标(mouseX, mouseY) && !slot.是否为空()) {
                    网络工具.发送到服务端(槽位配置请求包.清空(slot.获取索引()));
                    var capOpt = 玩家能力.获取技能能力(Minecraft.getInstance().player);
                    capOpt.ifPresent(cap -> {
                        cap.获取当前预设().设置槽位技能(slot.获取索引(), null);
                        刷新装备槽位内容();
                    });
                    return true;
                }
            }
            return super.点击页面(mouseX, mouseY, button);
        }

        // 左键处理
        if (button == 0) {
            if (处理右侧按钮点击(mx, my)) {
                return true;
            }

            // 点击网格槽位
            for (int i = 0; i < 网格槽位列表.size(); i++) {
                GUI槽位 slot = 网格槽位列表.get(i);
                if (slot.包含坐标(mouseX, mouseY) && slot.获取内容() instanceof 技能槽位内容 content) {
                    拖拽.开始按下(content, i, mouseX, mouseY);
                    当前拖拽内容 = content;
                    当前拖拽来源 = 拖拽来源类型.网格;
                    拖拽来源索引 = i;
                    return true;
                }
            }

            // 点击装备槽位
            for (GUI槽位 slot : 装备槽位列表) {
                if (slot.包含坐标(mouseX, mouseY) && slot.获取内容() instanceof 技能槽位内容 content) {
                    拖拽.开始按下(content, slot.获取索引(), mouseX, mouseY);
                    当前拖拽内容 = content;
                    当前拖拽来源 = 拖拽来源类型.装备槽位;
                    拖拽来源索引 = slot.获取索引();
                    return true;
                }
            }
            锁定技能 = 最近查看 = null;
        }

        return super.点击页面(mouseX, mouseY, button);
    }

    /**
     * 处理预设标签区域的点击
     * @return 是否处理了点击
     */
    private boolean 处理预设标签点击(int mx, int my, int button) {
        int startX = guiLeft + GRID_X;
        int y = guiTop + TAB_Y;

        var capOpt = 玩家能力.获取技能能力(Minecraft.getInstance().player);
        if (capOpt.isEmpty()) {
            return false;
        }

        var cap = capOpt.get();
        int presetCount = cap.获取预设数量();
        int visibleCount = Math.min(presetCount, MAX_VISIBLE_TABS);

        // 检查是否点击了预设标签
        for (int i = 0; i < visibleCount; i++) {
            int tabX = startX + i * (TAB_WIDTH + 2);
            if (mx >= tabX && mx < tabX + TAB_WIDTH && my >= y && my < y + TAB_HEIGHT) {

                // 如果正在等待删除确认
                if (待删除的预设索引 == i) {
                    if (button == 0) {
                        // 左键确认删除
                        网络工具.发送到服务端(预设管理请求包.删除(i));
                        cap.删除预设(i);
                        初始化装备槽位();
                        待删除的预设索引 = -1;
                        return true;
                    } else if (button == 1) {
                        // 右键取消
                        待删除的预设索引 = -1;
                        return true;
                    }
                }

                if (button == 0) {
                    // 左键：切换或双击重命名
                    long currentTime = System.currentTimeMillis();

                    // 检查是否是双击
                    if (上次点击的标签索引 == i && (currentTime - 上次点击时间) < 双击间隔毫秒) {
                        // 双击 - 重命名
                        打开重命名对话框(i);
                        上次点击时间 = 0;
                        上次点击的标签索引 = -1;
                    } else {
                        // 单击 - 切换预设
                        网络工具.发送到服务端(new 预设切换请求包(i));
                        cap.切换预设(i);
                        初始化装备槽位();

                        上次点击时间 = currentTime;
                        上次点击的标签索引 = i;
                    }
                    return true;

                } else if (button == 1) {
                    // 右键：进入删除确认状态
                    if (presetCount <= 1) {
                        return true;
                    }

                    待删除的预设索引 = i;
                    删除确认开始时间 = System.currentTimeMillis();
                    return true;
                }
            }
        }

        // 检查是否点击了 [+] 按钮
        if (button == 0&& presetCount < 10) {
            int addBtnX = startX + visibleCount * (TAB_WIDTH + 2);
            if (mx >= addBtnX && mx < addBtnX + ADD_BTN_SIZE
                    && my >= y && my < y + ADD_BTN_SIZE) {
                打开新建对话框();
                return true;
            }
        }

        // 点击了标签区域以外的地方，取消删除确认
        待删除的预设索引 = -1;

        return false;
    }

    /**
     * 打开新建预设对话框
     */
    private void 打开新建对话框() {
        var capOpt = 玩家能力.获取技能能力(Minecraft.getInstance().player);
        if (capOpt.isEmpty()) {
            return;
        }

        int nextIndex = capOpt.get().获取预设数量() + 1;
        String defaultName = "预设" + nextIndex;

        文本输入对话框.显示(
                本地化工具.GUI("title.input_preset_name"),
                defaultName,
                16,
                result -> {
                    if (result != null && !result.isBlank()) {
                        网络工具.发送到服务端(预设管理请求包.新建(result));
                        玩家能力.获取技能能力(Minecraft.getInstance().player).ifPresent(cap -> {
                            cap.添加预设(new 技能预设(result));
                        });
                    }
                }
        );
    }

    /**
     * 打开重命名对话框
     */
    private void 打开重命名对话框(int presetIndex) {
        var capOpt = 玩家能力.获取技能能力(Minecraft.getInstance().player);
        if (capOpt.isEmpty()) {
            return;
        }

        String currentName = capOpt.get().获取所有预设().get(presetIndex).获取名称();

        文本输入对话框.显示(
                本地化工具.GUI("title.rename_preset"),
                currentName,
                16,
                result -> {
                    if (result != null && !result.isBlank()) {
                        网络工具.发送到服务端(预设管理请求包.重命名(presetIndex, result));
                        玩家能力.获取技能能力(Minecraft.getInstance().player).ifPresent(cap -> {
                            if (presetIndex < cap.获取预设数量()) {
                                cap.获取所有预设().get(presetIndex).设置名称(result);
                            }
                        });
                    }
                }
        );
    }

    private boolean 处理右侧按钮点击(int mx, int my) {
        if (右侧按钮列表 == null) return false;

        int baseX = 侧栏X();
        int baseY = guiTop;

        var buttons = 可见按钮();
        for (int i = 0; i < buttons.size(); i++) {
            int y = baseY + i * (SIDE_BTN_HEIGHT + SIDE_BTN_GAP);

            if (mx >= baseX && mx < baseX + SIDE_BTN_WIDTH
                    && my >= y && my < y + SIDE_BTN_HEIGHT) {
                buttons.get(i).点击动作().run();
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean 拖动页面(double mouseX, double mouseY, int button, double dragX, double dragY) {
        // 滚动条拖动
        if (button == 0 && 滚动条.mouseDragged(mouseX, mouseY, button, dragX, dragY)) {
            return true;
        }

        // 技能拖拽
        if (button == 0) {
            拖拽.更新拖拽(mouseX, mouseY);
        }
        return super.拖动页面(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    protected boolean 松开页面(double mouseX, double mouseY, int button) {
        操作栏.松开(button);
        // 滚动条释放
        if (滚动条.mouseReleased(mouseX, mouseY, button)) {
            return true;
        }

        // 技能拖拽结束
        if (button == 0 && 拖拽.是否鼠标按下中()) {
            技能槽位内容 content = 当前拖拽内容;
            拖拽来源类型 来源 = 当前拖拽来源;
            int 来源索引 = 拖拽来源索引;
            拖拽上下文.松开结果 result = 拖拽.结束拖拽();

            if (result == 拖拽上下文.松开结果.点击) 锁定技能 = content;
            if (result == 拖拽上下文.松开结果.拖拽完成 && content != null) {
                boolean 放到了槽位 = false;

                for (GUI槽位 slot : 装备槽位列表) {
                    if (slot.包含坐标(mouseX, mouseY)) {
                        int 目标索引 = slot.获取索引();
                        放到了槽位 = true;

                        if (来源 == 拖拽来源类型.装备槽位 && 来源索引 !=目标索引) {
                            网络工具.发送到服务端(槽位配置请求包.移动(来源索引, 目标索引));
                        } else if (来源 == 拖拽来源类型.网格) {
                            网络工具.发送到服务端(槽位配置请求包.设置(目标索引, content.获取ID()));
                        }

                        var capOpt = 玩家能力.获取技能能力(Minecraft.getInstance().player);
                        capOpt.ifPresent(cap -> {
                            var preset = cap.获取当前预设();
                            if (来源 == 拖拽来源类型.装备槽位 && 来源索引 != 目标索引) {
                                preset.设置槽位技能(来源索引, null);
                            }
                            preset.设置槽位技能(目标索引, content.获取ID());
                            刷新装备槽位内容();
                        });
                        break;
                    }
                }

                if (来源 == 拖拽来源类型.装备槽位 && !放到了槽位) {
                    网络工具.发送到服务端(槽位配置请求包.清空(来源索引));
                    var capOpt = 玩家能力.获取技能能力(Minecraft.getInstance().player);
                    capOpt.ifPresent(cap -> {
                        cap.获取当前预设().设置槽位技能(来源索引, null);
                        刷新装备槽位内容();
                    });
                }
            }

            当前拖拽内容 = null;
            当前拖拽来源 = 拖拽来源类型.无;
            拖拽来源索引 = -1;
        }
        return super.松开页面(mouseX, mouseY, button);
    }

    @Override
    protected boolean 滚动页面(double mouseX, double mouseY, double scrollX, double delta) {
        int gridLeft = guiLeft + GRID_X;
        int gridTop = guiTop + GRID_Y;

        boolean 在网格 = 滚动条.坐标在滚动区域内(mouseX, mouseY, gridLeft, gridTop,
                获取网格宽度(), 获取网格高度());
        if (滚动条.mouseScrolled(mouseX, mouseY, scrollX, delta, 在网格)) return true;
        return super.滚动页面(mouseX, mouseY, scrollX, delta);
    }

    // ==================== 按键处理 ====================

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (按键绑定.技能栏编辑键.matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void removed() {
        if (操作栏!=null) 操作栏.释放();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
