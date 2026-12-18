package com.v2t.puellamagi.foundation.client.hud;

import com.v2t.puellamagi.client.客户端状态管理;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

import java.util.function.BiFunction;

/**
 * HUD布局数据
 *
 * 通用的HUD布局存储类，包含位置、方向、缩放
 * 支持延迟计算的默认位置（解决需要屏幕尺寸的问题）
 */
public class HUD布局数据 {

    private final String hudId;
    private final boolean 支持方向;
    private final boolean 支持缩放;
    private final float 最小缩放, 最大缩放, 默认倍率;

    // 默认位置计算器：(屏幕宽, 屏幕高) -> [x, y]
    private final BiFunction<Integer, Integer, int[]> 默认位置计算器;

    // 当前值
    // 相对动态默认位置的偏移，不保存某个分辨率下的绝对坐标。
    private 仪表画幅.偏移 偏移 = 仪表画幅.偏移.原位;
    private boolean 编辑中;
    private I可编辑HUD.HUD方向 方向 = I可编辑HUD.HUD方向.横向;
    private float 缩放 = 1.0f;

    // 编辑模式备份
    private 仪表画幅.偏移 备份偏移;
    private I可编辑HUD.HUD方向 备份方向;
    private float 备份缩放;

    // 是否已从存储加载
    private boolean 已加载 = false;

    // ==================== 构造器 ====================

    /**
     * 固定默认位置（兼容旧用法）
     */
    public HUD布局数据(String hudId, int defaultX, int defaultY,boolean supportDirection, boolean supportScale,
                       float minScale, float maxScale) {
        this(hudId, (sw, sh) -> {
            float 基准 = new 仪表画幅(sw,sh).基准();
            return new int[]{Math.round(defaultX*基准),Math.round(defaultY*基准)};
        },supportDirection, supportScale, minScale, maxScale);
    }

    /**
     * 动态计算默认位置（如居中）
     */
    public HUD布局数据(String hudId, BiFunction<Integer, Integer, int[]> defaultPosCalculator,
                       boolean supportDirection, boolean supportScale,
                       float minScale, float maxScale) {
        this(hudId,defaultPosCalculator,supportDirection,supportScale,minScale,maxScale,1);
    }

    public HUD布局数据(String hudId, BiFunction<Integer,Integer,int[]> defaultPosCalculator,
                     boolean supportDirection, boolean supportScale, float minScale,float maxScale,float 默认倍率) {
        if (!Float.isFinite(默认倍率) || 默认倍率<=0) throw new IllegalArgumentException("Invalid HUD scale");
        this.默认倍率 = 默认倍率;
        this.hudId = hudId;
        this.默认位置计算器 = defaultPosCalculator;
        this.支持方向 = supportDirection;
        this.支持缩放 = supportScale;
        this.最小缩放 = minScale;
        this.最大缩放 = maxScale;
    }

    // ==================== 延迟加载 ====================

    /**
     * 确保数据已加载
     */
    private void 确保已加载() {
        if (!已加载) {
            // 动态锚点读取当前方向与实际尺寸，先恢复样式，再解析旧版位置。
            已加载 = true;
            从存储加载();
        }
    }

    // ==================== 位置 ====================

    public int 获取X() {
        确保已加载();
        return 获取默认位置()[0] + 偏移.横距(仪表画幅.当前());
    }

    public int 获取Y() {
        确保已加载();
        return 获取默认位置()[1] + 偏移.纵距(仪表画幅.当前());
    }

    public void 设置位置(int x, int y) {
        确保已加载();
        int[] 默认 = 获取默认位置();
        偏移 = 仪表画幅.当前().记录(x-默认[0],y-默认[1]);
    }

    /**
     * 获取默认位置（需要屏幕尺寸时动态计算）
     */
    public int[] 获取默认位置() {
        Minecraft mc = Minecraft.getInstance();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        return 默认位置计算器.apply(screenW, screenH);
    }

    /**
     * 限制位置在屏幕内
     */
    public int[] 限制在屏幕内(int posX, int posY, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        int clampedX = Math.max(0, Math.min(posX, screenW - width));
        int clampedY = Math.max(0, Math.min(posY, screenH - height));
        return new int[]{clampedX, clampedY};
    }

    // ==================== 方向 ====================

    public boolean 支持方向() {
        return 支持方向;
    }

    public I可编辑HUD.HUD方向 获取方向() {
        确保已加载();
        return 方向;
    }

    public void 设置方向(I可编辑HUD.HUD方向 dir) {
        if (支持方向) {
            确保已加载();
            this.方向 = dir;
        }
    }

    // ==================== 缩放 ====================

    public boolean 支持缩放() {
        return 支持缩放;
    }

    /** 编辑器只读写个人倍率，所有绘制和命中共用最终倍率。 */
    public float 显示倍率() { return 仪表画幅.当前().显示倍率(默认倍率 * 获取缩放()); }

    public float 获取缩放() {
        确保已加载();
        return 缩放;
    }

    public void 设置缩放(float scale) {
        if (支持缩放) {
            确保已加载();
            this.缩放 = Mth.clamp(scale, 最小缩放, 最大缩放);
        }
    }

    public float 获取最小缩放() {
        return 最小缩放;
    }

    public float 获取最大缩放() {
        return 最大缩放;
    }

    // ==================== 编辑模式 ====================

    public void 开始编辑() {
        if (编辑中) return; // 窗口resize再次init不能覆盖取消编辑的原始备份。
        确保已加载();
        编辑中 = true;
        备份偏移 = 偏移;
        备份方向 = 方向;
        备份缩放 = 缩放;
    }

    public void 取消编辑() {
        编辑中 = false;
        偏移 = 备份偏移;
        方向 = 备份方向;
        缩放 = 备份缩放;
    }

    public void 保存编辑() {
        编辑中 = false;
        保存到存储();
    }

    public void 重置为默认() {
        确保已加载();
        偏移 = 仪表画幅.偏移.原位;
        方向 = I可编辑HUD.HUD方向.横向;
        缩放 = 1.0f;
    }

    // ==================== 持久化 ====================

    private void 从存储加载() {
        if (支持方向) {
            String dirStr = 客户端状态管理.获取字符串("hud." + hudId + ".direction", "横向");
            方向 = "纵向".equals(dirStr) ? I可编辑HUD.HUD方向.纵向 : I可编辑HUD.HUD方向.横向;
        }

        if (支持缩放) {
            String 前缀 = "hud." + hudId + ".";
            float 旧值 = 客户端状态管理.获取浮点(前缀+"scale",1f);
            float 原基准 = 客户端状态管理.获取浮点(前缀+"scaleBase",1f);
            // 未调过的 100% 始终跟随默认值。显式调整过的倍率保留其实际尺寸。
            缩放 = Mth.clamp(换算个人倍率(旧值,原基准,默认倍率),最小缩放,最大缩放);
        }
        String 键 = "hud." + hudId + ".";
        int 版本 = 客户端状态管理.获取整数(键+"positionVersion",0);
        if (版本 == 3) {
            偏移 = new 仪表画幅.偏移(客户端状态管理.获取浮点(键+"relativeX",0),
                    客户端状态管理.获取浮点(键+"relativeY",0));
            return;
        }
        // 旧偏移只记录了 GUI 像素，首次读入的窗口作为换算参照。
        if (版本 == 2) {
            偏移 = 仪表画幅.当前().记录(客户端状态管理.获取整数(键+"offsetX",0),
                    客户端状态管理.获取整数(键+"offsetY",0));
        } else {
            int[] pos = 客户端状态管理.获取HUD位置(hudId);
            if (pos != null) 设置位置(pos[0],pos[1]);
        }
        保存位置();
    }

    static float 换算个人倍率(float 值,float 旧基准,float 新基准) {
        if (值==1f || !Float.isFinite(值) || !Float.isFinite(旧基准) || 旧基准<=0) return 1;
        return 值 * 旧基准 / 新基准;
    }

    private void 保存位置() {
        String 键 = "hud." + hudId + ".";
        客户端状态管理.设置浮点(键+"relativeX",偏移.横());
        客户端状态管理.设置浮点(键+"relativeY",偏移.纵());
        客户端状态管理.设置整数(键+"positionVersion",3);
    }

    private void 保存到存储() {
        保存位置();

        if (支持方向) {
            客户端状态管理.设置字符串("hud." + hudId + ".direction",
                    方向== I可编辑HUD.HUD方向.纵向 ? "纵向" : "横向");
        }

        if (支持缩放) {
            客户端状态管理.设置浮点("hud." + hudId + ".scaleBase", 默认倍率);
            客户端状态管理.设置浮点("hud." + hudId + ".scale", 缩放);
        }
    }
}
