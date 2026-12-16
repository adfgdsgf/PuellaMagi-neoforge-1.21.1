package com.v2t.puellamagi.client.clone;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

/**
 * 分身渲染验证（第0步·命根验证脚手架）。
 *
 * <p>职责：在客户端纯本地地生成一个"与本地玩家外形一致"的分身（含装备、皮肤、披风、模型mod外观），
 * 站在玩家面前，用于验证「客户端假玩家」这条技术路线能否被所有模型mod正确渲染。</p>
 *
 * <p>本类是验证脚手架，造分身的实际逻辑已抽到 {@link 分身实体#创建镜像} 由正式回放共用；
 * 本类只负责"摆在面前 + 命令清除"。正式回放走 {@link 分身驱动器}，与本脚手架互不干扰
 * （两者使用不同的实体网络 ID）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 分身渲染验证 {

    /**
     * 当前生成的验证分身实例（本地唯一）。再次生成前会先清除旧的。
     */
    @Nullable
    private static 分身实体 当前分身;

    /**
     * 验证分身在客户端世界占用的实体网络 ID（与正式回放 {@link 分身驱动器} 的 ID 区分）。
     */
    private static final int 分身实体ID = -8888;

    private 分身渲染验证() {
    }

    /**
     * 在本地玩家面前生成一个分身。若已有分身，先清除再重建。
     *
     * @return 操作结果文本（用于命令反馈），失败时说明原因
     */
    public static String 生成分身() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer 本体 = mc.player;
        ClientLevel level = mc.level;
        if (本体 == null || level == null) {
            return "当前没有进入世界，无法生成分身";
        }

        // 先清掉旧分身，避免叠加
        清除分身();

        // 复用统一工厂：随机 UUID + 真实玩家外观/装备
        分身实体 分身 = 分身实体.创建镜像(本体, level);
        分身.setId(分身实体ID);

        // 验证落点：玩家正前方 2 格，朝向与玩家相反（面对玩家）
        Vec3 前方 = 本体.getLookAngle().scale(2.0D);
        float 面向玩家的Yrot = 本体.getYRot() + 180.0F;
        分身.moveTo(本体.getX() + 前方.x, 本体.getY(), 本体.getZ() + 前方.z, 面向玩家的Yrot, 0.0F);
        分身.setYBodyRot(面向玩家的Yrot);
        分身.setYHeadRot(面向玩家的Yrot);

        level.addEntity(分身);
        当前分身 = 分身;

        return "已在面前生成分身（皮肤来源=" + 本体.getUUID() + "）";
    }

    /**
     * 清除当前验证分身（若存在）。
     *
     * @return 操作结果文本
     */
    public static String 清除分身() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level != null) {
            level.removeEntity(分身实体ID, Entity.RemovalReason.DISCARDED);
        }
        boolean 有旧分身 = 当前分身 != null;
        当前分身 = null;
        return 有旧分身 ? "已清除分身" : "当前没有分身";
    }
}
