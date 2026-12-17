package com.v2t.puellamagi.foundation.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 实体工具
 *
 * 提供服务端实体查找的通用方法
 * 消除多个文件中重复定义的实体查找逻辑
 *
 * 使用场景：
 * - 复刻引擎：按UUID查找被控制实体/被锁定玩家
 * - 录制管理器：按UUID查找被录制实体
 * - 回放校验器：按UUID查找玩家
 * - 世界快照：按UUID查找实体ID
 */
public final class 实体工具 {

    private 实体工具() {}

    /**
     * 按UUID查找实体
     *
     * 遍历维度中所有实体，按UUID匹配
     * 适用于服务端（ServerLevel）
     *
     * @param level 服务端维度
     * @param uuid  目标实体的UUID
     * @return 找到的实体，未找到返回null
     */
    @Nullable
    public static Entity 按UUID查找实体(ServerLevel level, UUID uuid) {
        for (Entity entity : level.getAllEntities()) {
            if (entity.getUUID().equals(uuid)) {
                return entity;
            }
        }
        return null;
    }

    /**
     * 按UUID查找实体ID
     *
     * 返回实体的数值ID而非实体引用
     * 用于世界快照等需要ID而非引用的场景
     *
     * @param level 服务端维度
     * @param uuid  目标实体的UUID
     * @return 找到的实体ID，未找到返回-1
     */
    public static int 按UUID查找实体ID(ServerLevel level, UUID uuid) {
        for (Entity entity : level.getAllEntities()) {
            if (entity.getUUID().equals(uuid)) {
                return entity.getId();
            }
        }
        return -1;
    }

    // ==================== 几何基准点 ====================

    /**
     * 求实体的<b>身体中心</b>（脚底往上半个身高），而非脚底或眼睛。
     *
     * <h3>为什么需要这个"第三个基准点"</h3>
     * 原版只给了脚底（{@code position()}）与眼睛（{@code getEyePosition()}）。但"包住整个实体的
     * 球形/对称效果"两者都不能用：以脚底为心则下半球埋进地面，以眼睛为心则下半身露在效果之外。
     * 故这类效果需要身体中心。
     *
     * <h3>为什么必须收敛成一个方法</h3>
     * 这个基准点会<b>同时被服务端判定与客户端渲染使用</b>（服务端算"这一击打在球面哪个方位"、
     * 客户端算"球画在哪"）。两边各写一遍 {@code getY() + getBbHeight() * 0.5} 的话，
     * 任何一侧改了口径就会造成"判定位置与看到的位置错开"——这种错位表现为
     * "明明打中了盾却从空处穿过"，且因为两处代码看起来都对而极难排查。收敛成单一方法即从根上消除。
     *
     * @param entity 目标实体
     * @return 身体中心的世界坐标
     */
    public static Vec3 求身体中心(Entity entity) {
        return new Vec3(
                entity.getX(),
                entity.getY() + entity.getBbHeight() * 0.5,
                entity.getZ());
    }

    /**
     * 求实体身体中心的<b>渲染帧插值</b>位置（客户端渲染专用）。
     *
     * <p>渲染必须用插值位置：实体逻辑位置每 tick(20Hz) 才更新一次，而画面是逐帧的。
     * 若用当前 tick 位置，挂在实体上的效果会以 20Hz 跳着跟随，而实体模型本身是插值的
     * → 效果与实体错位抖动。</p>
     *
     * <h3>为什么必须手写 lerp，绝不可用 {@code entity.getX(partialTick)}</h3>
     * {@code Entity.getX(double)/getY(double)/getZ(double)} <b>不是插值方法</b>，
     * 尽管它的签名看起来正好能接收 partialTick。它实际做的是"按碰撞箱尺寸取比例偏移"
     * （原版用来在实体体积内随机撒粒子），形如 {@code position.x + getBbWidth() * scale}。
     *
     * <p>把 partialTick 传进去的后果：每个 tick 内 partialTick 从 0 走到 1，
     * 返回的坐标就沿着<b>碰撞箱对角线整体扫过一遍</b> → 效果每帧被拉到不同位置，
     * 表现为剧烈来回抽搐并拖出残影，且<b>玩家静止时照样抽</b>（因为抖动来自 partialTick
     * 本身的推进，与实体是否移动无关）。本项目实测踩过此坑：诊断日志里球心摆幅为
     * X≈0.55 / Y≈1.65 / Z≈0.55，与玩家碰撞箱 0.6×1.8×0.6 精确成比例，即为铁证。</p>
     *
     * <p>正确做法是 {@code Mth.lerp(partialTick, xOld, getX())}——与原版
     * {@code LevelRenderer} 渲染实体所用的插值完全同源，故效果与实体模型逐帧严格对齐。</p>
     *
     * @param entity      目标实体
     * @param partialTick 当前渲染帧的帧内进度 [0,1]
     * @return 插值后的身体中心世界坐标
     */
    public static Vec3 求身体中心(Entity entity, float partialTick) {
        double x = Mth.lerp(partialTick, entity.xOld, entity.getX());
        double y = Mth.lerp(partialTick, entity.yOld, entity.getY());
        double z = Mth.lerp(partialTick, entity.zOld, entity.getZ());
        return new Vec3(x, y + entity.getBbHeight() * 0.5, z);
    }
}
