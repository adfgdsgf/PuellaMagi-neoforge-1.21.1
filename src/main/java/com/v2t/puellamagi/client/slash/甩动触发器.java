// 文件路径: src/main/java/com/v2t/puellamagi/client/slash/甩动触发器.java

package com.v2t.puellamagi.client.slash;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.core.network.packets.c2s.斩击请求包;
import com.v2t.puellamagi.util.网络工具;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * 客户端鼠标甩动检测器（通用类）
 *
 * 配合按住模式使用：
 * 1. 按住技能键 → 激活检测
 * 2. 鼠标动了 → 开始记录甩动（记录起始视角）
 * 3. 鼠标"大致停下来" → 触发斩击
 * 4. 可以继续甩→停→甩→停 连续触发
 * 5. 松开技能键 → 停止检测
 *
 * 没有最大持续时间限制（不判定"转头"）
 * 没有速度阈值（动了就开始记录）
 * 只有一个结束判定：速度连续几帧低于阈值=大致停下来了
 *
 * 使用 getViewYRot(partialTick)/getViewXRot(partialTick) 采样
 * 和游戏渲染准星完全同步
 */
public final class 甩动触发器 {
    private 甩动触发器() {}

    // ==================== 状态 ====================

    /** 是否激活（按住技能键时为true） */
    private static boolean 激活 = false;

    /** 是否处于"甩动中"状态（鼠标正在移动） */
    private static boolean 甩动中 = false;

    /** 甩动开始时的视角 */
    private static float 起始Yaw = 0f;
    private static float 起始Pitch = 0f;

    /** 甩动期间的峰值速度 */
    private static float 峰值速度 = 0f;

    /** 甩动已持续的帧数 */
    private static int 甩动持续帧 = 0;

    /** 连续低速帧计数（用于判定"大致停下来"） */
    private static int 低速帧计数 = 0;

    /** 冷却计数（帧） */
    private static int 冷却计数 = 0;

    /** 启动延迟计数（帧），激活后前几帧不检测，避免按键抖动触发 */
    private static int 启动延迟 = 0;

    /** 上一帧的视角 */
    private static float 上次Yaw = 0f;
    private static float 上次Pitch = 0f;
    private static boolean 已初始化 = false;

    // ==================== 可调参数 ====================

    /** 开始判定：速度高于此值=鼠标在动（很低，基本上动了就算） */
    private static final float 开始阈值 = 0.05f;

    /** 结束判定：速度低于此值=接近停止 */
    private static final float 减速阈值 = 0.15f;

    /** 连续多少帧低于减速阈值才判定为"大致停下来" */
    private static final int 停止确认帧数 = 5;

    /** 最小甩动帧数（至少移动这么多帧才算有效甩动，防止微小抖动） */
    private static final int 最小甩动帧数 = 3;

    /** 最小甩动角度（起点到终点的角度偏移至少这么大才算有效斩击，防止微小移动触发） */
    private static final float 最小甩动角度 = 5.0f;

    /** 激活后等待多少帧才开始检测（避免按键瞬间手抖触发） */
    private static final int 启动延迟帧数 = 1;

    /** 冷却帧数（触发后短暂不检测，准备下一次甩动） */
    private static final int 冷却帧数 = 0;

    /** 回调 */
    private static Consumer<甩动数据> 回调 = null;

    // ==================== 公共API ====================

    public static void 设置激活(boolean 状态) {
        if (激活 == 状态) return;

        if (!状态 && 甩动中) {
            // 松手时如果正在甩动中 → 立即触发斩击
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
                float 当前Yaw = mc.player.getViewYRot(partialTick);
                float 当前Pitch = mc.player.getViewXRot(partialTick);

                // 检查最小甩动距离
                float 偏移Yaw = Math.abs(Mth.wrapDegrees(当前Yaw - 起始Yaw));
                float 偏移Pitch = Math.abs(当前Pitch - 起始Pitch);
                float 总偏移 = (float) Math.sqrt(偏移Yaw * 偏移Yaw + 偏移Pitch * 偏移Pitch);

                if (甩动持续帧 >= 最小甩动帧数 && 总偏移 >= 最小甩动角度) {
                    触发斩击(当前Yaw, 当前Pitch);
                }
            }
        }

        激活 = 状态;
        if (状态) {
            启动延迟 = 启动延迟帧数;
            斩击拖影渲染器.重置起点();
        } else {
            重置状态();
        }
        PuellaMagi.LOGGER.debug("甩动触发器 激活状态: {}", 状态);
    }

    public static boolean 是否激活() {
        return 激活;
    }

    public static void 设置回调(Consumer<甩动数据> callback) {
        回调 = callback;
    }

    /** 拖影渲染器用来区分颜色 */
    public static float 获取速度阈值() { return 开始阈值; }
    public static float 获取结束阈值() { return 减速阈值; }

    // ==================== 核心检测逻辑 ====================

    /**
     * 每渲染帧调用
     */
    public static void tick() {
        if (!激活) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (mc.screen != null) return;

        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
        float 当前Yaw = mc.player.getViewYRot(partialTick);
        float 当前Pitch = mc.player.getViewXRot(partialTick);

        if (!已初始化) {
            上次Yaw = 当前Yaw;
            上次Pitch = 当前Pitch;
            已初始化 = true;
            return;
        }

        // 启动延迟
        if (启动延迟 > 0) {
            启动延迟--;
            上次Yaw = 当前Yaw;
            上次Pitch = 当前Pitch;
            return;
        }

        // 冷却中
        if (冷却计数 > 0) {
            冷却计数--;
            上次Yaw = 当前Yaw;
            上次Pitch = 当前Pitch;
            return;
        }

        float deltaYaw = Mth.wrapDegrees(当前Yaw - 上次Yaw);
        float deltaPitch = 当前Pitch - 上次Pitch;
        float 速度 = (float) Math.sqrt(deltaYaw * deltaYaw + deltaPitch * deltaPitch);

        // 推送拖影数据
        斩击拖影渲染器.推送数据(deltaYaw, deltaPitch, 速度);

        if (!甩动中) {
            // 未甩动：检测是否开始移动
            if (速度 > 开始阈值) {
                甩动中 = true;
                起始Yaw = 上次Yaw;
                起始Pitch = 上次Pitch;
                峰值速度 = 速度;
                甩动持续帧 = 1;
                低速帧计数 = 0;
            }
        } else {
            // 甩动中
            甩动持续帧++;
            峰值速度 = Math.max(峰值速度, 速度);

            if (速度 < 减速阈值) {
                // 速度低于减速阈值，累加低速帧计数
                低速帧计数++;
                if (低速帧计数 >= 停止确认帧数) {
                    // 连续几帧低速 = "大致停下来了"
                    // 检查最小甩动距离（角度偏移）
                    float 偏移Yaw = Math.abs(Mth.wrapDegrees(当前Yaw - 起始Yaw));
                    float 偏移Pitch = Math.abs(当前Pitch - 起始Pitch);
                    float 总偏移 = (float) Math.sqrt(偏移Yaw * 偏移Yaw + 偏移Pitch * 偏移Pitch);

                    if (甩动持续帧 >= 最小甩动帧数 && 总偏移 >= 最小甩动角度) {
                        触发斩击(当前Yaw, 当前Pitch);
                    }
                    重置状态();
                }
            } else {
                // 速度回升，重置低速帧计数
                低速帧计数 = 0;
            }
        }

        上次Yaw = 当前Yaw;
        上次Pitch = 当前Pitch;
    }

    // ==================== 内部方法 ====================

    private static void 触发斩击(float 结束Yaw, float 结束Pitch) {
        float 中间Yaw = 起始Yaw + Mth.wrapDegrees(结束Yaw - 起始Yaw) / 2.0f;
        float 中间Pitch = (起始Pitch + 结束Pitch) / 2.0f;
        Vec3 发射方向 = 计算方向向量(中间Yaw, 中间Pitch);

        float deltaYaw = Mth.wrapDegrees(结束Yaw - 起始Yaw);
        float deltaPitch = 结束Pitch - 起始Pitch;
        // 注意：Minecraft中pitch向下为正，但世界空间中Y轴向上为正
        // 所以deltaPitch取反，使切割角度与世界空间一致
        float 切割角度 = (float) Math.atan2(-deltaPitch, deltaYaw);
        // 划线角度 = 这一甩视角转过的总角度（度），决定斩击楔形张开多大。
        // 它是"划过的角度"，与甩动快慢（速度）无关——别和上面的 峰值速度 字段混淆。
        float 划线角度 = (float) Math.sqrt(deltaYaw * deltaYaw + deltaPitch * deltaPitch);

        甩动数据 data = new 甩动数据(
                发射方向, 切割角度, 划线角度,
                起始Yaw, 起始Pitch,
                结束Yaw, 结束Pitch
        );

        PuellaMagi.LOGGER.debug("斩击触发！持续{}帧, 划线角度={}, 方向={}",
                甩动持续帧,
                String.format("%.1f", 划线角度),
                发射方向);

        if (回调 != null) {
            回调.accept(data);
        } else {
            发送网络包(data);
        }

        冷却计数 = 冷却帧数;
    }

    private static void 发送网络包(甩动数据 data) {
        网络工具.发送到服务端(new 斩击请求包(
                (float) data.获取发射方向().x,
                (float) data.获取发射方向().y,
                (float) data.获取发射方向().z,
                data.获取切割角度(),
                data.获取划线角度()
        ));
    }

    /**
     * 从Yaw和Pitch计算方向向量
     * 直接使用Minecraft原版的Entity.calculateViewVector相同公式
     */
    private static Vec3 计算方向向量(float yaw, float pitch) {
        float pitchRad = pitch * ((float) Math.PI / 180f);
        float yawRad = -yaw * ((float) Math.PI / 180f);
        float cosYaw = Mth.cos(yawRad);
        float sinYaw = Mth.sin(yawRad);
        float cosPitch = Mth.cos(pitchRad);
        float sinPitch = Mth.sin(pitchRad);
        return new Vec3(sinYaw * cosPitch, -sinPitch, cosYaw * cosPitch);
    }

    private static void 重置状态() {
        甩动中 = false;
        峰值速度 = 0f;
        甩动持续帧 = 0;
        低速帧计数 = 0;
    }

    public static void 清除全部() {
        激活 = false;
        重置状态();
        冷却计数 = 0;
        已初始化 = false;
    }
}
