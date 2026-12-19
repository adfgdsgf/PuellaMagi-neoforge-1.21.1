package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.foundation.client.ui.界面字体;
import com.v2t.puellamagi.client.gui.component.灵思显现;
import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.client.gui.component.心之种仪表;
import com.v2t.puellamagi.foundation.client.hud.HUD布局数据;
import com.v2t.puellamagi.foundation.client.hud.I可编辑HUD;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.心之种读数;
import com.v2t.puellamagi.system.series.impl.心之种系列;
import com.v2t.puellamagi.foundation.client.render.渲染工具;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

public final class 心之种HUD implements LayeredDraw.Layer, I可编辑HUD {
    public static final 心之种HUD INSTANCE = new 心之种HUD();
    private final HUD布局数据 布局 = new HUD布局数据(获取HUD标识(), 6, 31, false, true, .65f, 2f);
    private boolean 编辑中;
    private 心之种读数 预览;

    private 心之种HUD() {}
    public void 设置预览(@Nullable 心之种读数 preview) { 预览 = preview; }

    @Override public boolean 当前是否显示(Player p) {
        if (p == null) return false;
        if (预览 != null) return true;
        return 契约管理器.属于系列(p,心之种系列.ID);
    }

    @Override public void render(GuiGraphics g, DeltaTracker time) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (!当前是否显示(p) || !编辑中 && (mc.options.hideGui ||
                com.v2t.puellamagi.client.heartseed.workspace.魔力开发空间.光幕中())) return;
        var data = 预览 != null ? 预览 : 心之种读数.读取(p.getData(模组附件.变身能力).获取当前阶段索引(),
                p.getData(模组附件.资源池能力));
        if (!编辑中 && 预览 == null && mc.screen == null) 灵思显现.绘制(g, p, data, time.getGameTimeDeltaPartialTick(false));
        int[] pos = 获取当前位置();
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(pos[0], pos[1], 0);
            float 倍率 = 布局.显示倍率();
            pose.scale(倍率, 倍率, 1);
            心之种仪表.绘制(g, 界面字体.获取(), data, 预览 != null);
        } finally {
            pose.popPose();
        }
    }

    @Override public String 获取HUD标识() { return 心之种系列.ID.getPath(); }
    @Override public Component 获取显示名称() { return 心之种系列.INSTANCE.获取名称(); }
    @Override public int[] 获取当前位置() {
        int[] size = 获取尺寸();
        return 布局.限制在屏幕内(布局.获取X(), 布局.获取Y(), size[0], size[1]);
    }
    @Override public void 设置位置(int x, int y) { 布局.设置位置(x, y); }
    @Override public int[] 获取默认位置() { return 布局.获取默认位置(); }
    @Override public int[] 获取尺寸() {
        float 倍率 = 布局.显示倍率();
        return new int[]{Math.round(心之种仪表.宽 * 倍率), Math.round(心之种仪表.高 * 倍率)};
    }
    @Override public boolean 支持缩放() { return 布局.支持缩放(); }
    @Override public float 获取缩放() { return 布局.获取缩放(); }
    @Override public void 设置缩放(float scale) { 布局.设置缩放(scale); }
    @Override public float 获取最小缩放() { return 布局.获取最小缩放(); }
    @Override public float 获取最大缩放() { return 布局.获取最大缩放(); }
    @Override public boolean 是否编辑模式() { return 编辑中; }
    @Override public void 进入编辑模式() { 编辑中 = true; 布局.开始编辑(); }
    @Override public void 退出编辑模式(boolean save) {
        if (save) 布局.保存编辑();
        else 布局.取消编辑();
        编辑中 = false;
    }
    @Override public void 重置为默认() { 布局.重置为默认(); }
    @Override public void 绘制编辑边框(GuiGraphics g, boolean selected) {
        int[] pos = 获取当前位置(), size = 获取尺寸();
        渲染工具.绘制边框矩形(g, pos[0]-2, pos[1]-2, size[0]+4, size[1]+4, selected ? 渲染工具.颜色_金色 : 0xFFFFFF00, 0, 2);
    }
}
