// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/破坏诊断HUD.java

package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.foundation.client.ui.界面字体;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * 破坏诊断 HUD——把最近目标的切面几何事实列成文字（客户端，纯可视化）
 *
 * 只显示【客观量】，不显示任何"是否致死/是否断腿"的结论——
 * 那正是还没定下来的东西，先给结论会让观测被自己的假设污染
 * （见 plans/肢体破坏-阶段4判定-方案与边界档案.md）。
 *
 * 只画最近一个目标：多目标同屏会把屏幕塞满，而验证判定规则一次看一个就够。
 */
public final class 破坏诊断HUD implements LayeredDraw.Layer {

    public static final 破坏诊断HUD INSTANCE = new 破坏诊断HUD();

    private 破坏诊断HUD() {}

    private static final int 起始X = 6;
    private static final int 起始Y = 6;
    private static final int 行高 = 10;
    private static final int 标题色 = 0xFF6EE7B7;
    private static final int 正文色 = 0xFFE5E7EB;
    private static final int 强调色 = 0xFFFCA5A5;

    @Override
    public void render(GuiGraphics guiGraphics, DeltaTracker deltaTracker) {
        if (!破坏诊断.是否开启()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LivingEntity 目标 = 破坏诊断.最近目标();
        if (目标 == null) {
            guiGraphics.drawString(界面字体.获取(), "[破坏诊断] 已开启：附近无带破坏的生物", 起始X, 起始Y, 标题色);
            return;
        }

        破坏诊断.身体参照 参照 = 破坏诊断.读参照(目标);
        身体地图.地图 地图 = 身体地图.获取(目标.getId());

        List<String> 行 = new ArrayList<>();
        行.add(String.format("[破坏诊断] %s   碰撞箱 宽%.2f 高%.2f   导航 %s",
                目标.getName().getString(), 参照.盒宽(), 参照.盒高(), 参照.导航类型()));

        if (地图 == null) {
            行.add("身体地图：尚未构建（等待渲染链捕获矩阵，走动一下或砍一刀）");
        } else {
            行.add(String.format("身体地图：%d 个区域   高度 %.2f ~ %.2f   蓝=支撑 白=主体 橙=末端 紫=中间",
                    地图.区域s().size(), 地图.全体最低(), 地图.全体最高()));
            行.add("");
            for (身体地图.区域 区 : 地图.区域s()) {
                身体地图.角色 角 = 地图.取角色(区.部件名());
                行.add(String.format("%-6s %-22s 高 %.2f~%.2f   占全身 %.1f%%   邻接 %d",
                        角.name(), 区.部件名(),
                        区.盒().minY, 区.盒().maxY,
                        地图.占比(区) * 100.0,
                        地图.相邻表().getOrDefault(区.部件名(), List.of()).size()));
            }
        }

        int y = 起始Y;
        for (int i = 0; i < 行.size(); i++) {
            String 文 = 行.get(i);
            int 色 = i == 0 ? 标题色 : (文.startsWith("支撑") || 文.startsWith("末端") ? 强调色 : 正文色);
            guiGraphics.drawString(界面字体.获取(), 文, 起始X, y, 色);
            y += 行高;
        }
    }
}
