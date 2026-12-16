package com.v2t.puellamagi.client.clone;

import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 分身驱动器（§17 AI分身回放·正式回放期）。
 *
 * <p>职责：在墓志铭回放期间，于客户端本地生成一个"与本地玩家外形一致"的分身（{@link 分身实体}），
 * 并让它被"镜像玩家"（第1批=本地玩家本人）的命运帧驱动重演这一段。</p>
 *
 * <p>本类只负责分身的<b>生命周期与身份识别</b>（生成/持有/清除/判定是否分身/给出镜像玩家UUID）；
 * 真正的逐帧状态披挂走 {@link com.v2t.puellamagi.mixin.epitaph.client.EpitaphReplayClientLevelMixin}
 * 的分身分支，复用 {@link 实体帧数据#应用到活体}。</p>
 *
 * <p><b>解放本体的正确范式（§19 修正）</b>：本体<b>不冻结</b>——照常 tick、自己走输入回放，
 * MC 正常推进它的动画状态（挥手/拉弓），故第一人称手臂（贴屏幕、只取动画姿态、不取世界位置）流畅不抽。
 * 本体位置偏不偏<b>无所谓</b>，因为本体身体渲染被整体隐藏（连碰撞箱也看不见）。
 * 相机锁在分身上 → 镜头位置/朝向跟分身（准）。于是：镜头准 + 第一人称手活 + 本体不可见，三者兼得。</p>
 *
 * <p>分身 UUID 是随机的（客户端世界 UUID 去重，不能与本体同 UUID），因此不在服务端下发的帧表里，
 * 需通过 {@link #获取镜像玩家UUID()} 主动取"它要镜像的真实玩家"的帧来驱动。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 分身驱动器 {

    /**
     * 当前持有的分身。null 表示当前无分身。
     */
    @Nullable
    private static 分身实体 当前分身;

    /**
     * 分身镜像的真实玩家 UUID（第1批固定为本地玩家本人）。
     * 驱动时用它去帧表里取命运帧。
     */
    @Nullable
    private static UUID 镜像玩家UUID;

    /**
     * 分身在客户端世界占用的实体网络 ID。
     * 用固定大负数，避免与服务端实体冲突，便于精确移除。
     * 与渲染验证脚手架用的 -8888 区分，防止两套同时存在时互相覆盖。
     */
    private static final int 分身实体ID = -8889;

    private 分身驱动器() {
    }

    /**
     * 确保分身已存在（镜像本地玩家）。回放期每帧调用，内部幂等：已存在则直接返回。
     *
     * @param 本体  本地玩家（外形/装备来源）
     * @param level 客户端世界
     */
    public static void 确保分身(LocalPlayer 本体, ClientLevel level) {
        if (当前分身 != null && !当前分身.isRemoved()) {
            return;
        }
        分身实体 分身 = 分身实体.创建镜像(本体, level);
        分身.setId(分身实体ID);
        level.addEntity(分身);
        当前分身 = 分身;
        镜像玩家UUID = 本体.getUUID();

        // 相机按视角分流（§19 手抖修正）：见 刷新相机()。
        刷新相机();
    }

    /**
     * 按当前视角模式刷新相机绑定（§19 手抖修正，每渲染帧调用以响应 F5 切换）。
     *
     * <p>根因：第一人称那只手画的是<b>本体</b>（ItemInHandRenderer 读 minecraft.player），
     * 本体走输入回放、位置一直在动；若相机锁<b>分身</b>（位置 lerp 平滑，与本体不同步），
     * 手跟本体、镜头跟分身 → 两套不同步 → 手相对画面抖。</p>
     *
     * <p>解法——相机随视角分流，与 MC 设计一致：</p>
     * <ul>
     *   <li>第一人称：相机回<b>本体</b>。手和镜头同源（都本体）→ 自洽不抖；本体身体在第一人称本就不渲染。</li>
     *   <li>第三人称：相机锁<b>分身</b>。看分身全身重演（已验证丝滑）。</li>
     * </ul>
     */
    public static void 刷新相机() {
        if (当前分身 == null || 当前分身.isRemoved()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean 第一人称 = mc.options.getCameraType().isFirstPerson();
        // 第一人称→本体（手镜头同源、不抖）；第三人称→分身（看全身）
        mc.setCameraEntity(第一人称 ? mc.player : 当前分身);
    }

    /**
     * 是否处于"分身回放模式"：分身已生成且存活。
     * 本体渲染隐藏据此判定（§19 修正）。
     */
    public static boolean 是否活跃() {
        return 当前分身 != null && !当前分身.isRemoved();
    }

    /**
     * 判定给定实体是否就是当前分身（Mixin 用来分流到分身驱动分支）。
     */
    public static boolean 是否是当前分身(Entity entity) {
        return 当前分身 != null && entity == 当前分身;
    }

    /**
     * 分身要镜像的真实玩家 UUID，用于到帧表里取命运帧。无分身时返回 null。
     */
    @Nullable
    public static UUID 获取镜像玩家UUID() {
        return 镜像玩家UUID;
    }

    /**
     * 清除当前分身（回放结束/能力结束时调用）。
     */
    public static void 清除() {
        if (当前分身 == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // 先把相机还给本体，再移除分身（顺序很重要：避免相机指向已移除实体）
        mc.setCameraEntity(mc.player);
        ClientLevel level = mc.level;
        if (level != null) {
            level.removeEntity(分身实体ID, Entity.RemovalReason.DISCARDED);
        }
        当前分身 = null;
        镜像玩家UUID = null;
    }
}
