package com.v2t.puellamagi.core.registry;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.system.heartseed.enhance.强化分配;
import com.v2t.puellamagi.system.heartseed.放出阵列;
import com.v2t.puellamagi.system.heartseed.魔力放出器;
import com.v2t.puellamagi.system.development.玩家方案库;
import com.v2t.puellamagi.system.heartseed.enhance.强化方案;
import com.v2t.puellamagi.system.heartseed.enhance.强化状态;

import com.v2t.puellamagi.system.heartseed.workspace.魔力试样;
import com.v2t.puellamagi.system.heartseed.workspace.试样册;
import com.v2t.puellamagi.system.heartseed.飞行调配;
import com.v2t.puellamagi.system.development.技能作品集;
import com.v2t.puellamagi.system.heartseed.flow.魔力作品;
import com.v2t.puellamagi.system.heartseed.flow.塑造过程;
import com.v2t.puellamagi.system.heartseed.flow.魔力构思;
import com.v2t.puellamagi.system.heartseed.飞行供给;
import com.v2t.puellamagi.system.heartseed.meditation.灵思状态;
import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.heartseed.flow.雾群快照;
import com.v2t.puellamagi.system.magic.受约束区域;
import com.v2t.puellamagi.foundation.energy.能量掌控;
import com.v2t.puellamagi.system.resource.资源观测;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.heartseed.weave.布线结算;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import java.util.function.Supplier;
import com.v2t.puellamagi.system.transformation.变身能力;
import com.v2t.puellamagi.system.skill.技能能力;
import com.v2t.puellamagi.system.contract.契约能力;
import com.v2t.puellamagi.system.destruction.残缺能力;
import com.v2t.puellamagi.system.settings.玩家设置能力;
import com.v2t.puellamagi.system.resource.资源池能力;
import com.v2t.puellamagi.foundation.combat.武器槽;
import com.v2t.puellamagi.system.resource.出力分配;
import com.v2t.puellamagi.system.magic.魔力场;
import com.v2t.puellamagi.foundation.world.撞击场;
import com.v2t.puellamagi.system.heartseed.weave.线组快照;
import com.v2t.puellamagi.foundation.rope.拦截场;
import com.v2t.puellamagi.system.heartseed.weave.实线;
import com.v2t.puellamagi.system.heartseed.weave.环绕线组;
import com.v2t.puellamagi.system.heartseed.weave.丝线开发;
import com.v2t.puellamagi.system.heartseed.weave.悬丝;
import com.v2t.puellamagi.system.heartseed.weave.垂线快照;
import com.v2t.puellamagi.system.development.runtime.运用会话表;

/** 附件按需创建，死亡和跨维度的差异化复制统一交给核心事件。 */
public final class 模组附件 {
    public static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, 常量.MOD_ID);

    public static final Supplier<AttachmentType<武器槽>> 技能武器 =
            TYPES.register("skill_weapon", () -> AttachmentType.builder(武器槽::new)
                    .serialize(武器槽.编码).copyOnDeath()
                    .sync((主体, 接收人) -> 主体 == 接收人, 武器槽.同步).build());
    public static final Supplier<AttachmentType<Integer>> 武器进度 =
            TYPES.register("weapon_progress", () -> AttachmentType.builder(() -> 0)
                    .sync((主体, 接收人) -> 主体 == 接收人, ByteBufCodecs.VAR_INT).build());
    public static final Supplier<AttachmentType<变身能力>> 变身能力 =
            TYPES.register("transformation", () -> AttachmentType.serializable(变身能力::new).build());
    public static final Supplier<AttachmentType<技能能力>> 技能能力 =
            TYPES.register("skill", () -> AttachmentType.serializable(技能能力::new).build());
    public static final Supplier<AttachmentType<契约能力>> 契约能力 =
            TYPES.register("contract", () -> AttachmentType.serializable(契约能力::new).build());
    public static final Supplier<AttachmentType<残缺能力>> 残缺能力 =
            TYPES.register("destruction", () -> AttachmentType.serializable(残缺能力::new).build());
    public static final Supplier<AttachmentType<玩家设置能力>> 玩家设置能力 =
            TYPES.register("player_settings", () -> AttachmentType.serializable(玩家设置能力::new).build());
    // 激活能力声明的消费策略，客户端画板读取同一份同步结果。
    public static final Supplier<AttachmentType<Boolean>> 能力免耗 =
            TYPES.register("cast_exemption", () -> AttachmentType.builder(() -> false).sync(ByteBufCodecs.BOOL).build());
    public static final Supplier<AttachmentType<运用会话表>> 技能运用 =
            TYPES.register("skill_operations", () -> AttachmentType.builder(运用会话表::new).build());
    public static final Supplier<AttachmentType<布线结算>> 待算布线 =
            TYPES.register("thread_constraints", () -> AttachmentType.builder(布线结算::new).build());
    public static final Supplier<AttachmentType<拦截场<实线>>> 在场丝线 =
            TYPES.register("thread_field", () -> AttachmentType.builder(实线::建场).build());
    public static final Supplier<AttachmentType<悬丝.集合>> 环绕悬丝 =
            TYPES.register("coil_tails", () -> AttachmentType.builder(() -> 悬丝.集合.空).sync(悬丝.集合.CODEC).build());
    public static final Supplier<AttachmentType<垂线快照>> 连线悬丝 =
            TYPES.register("thread_tails", () -> AttachmentType.builder(() -> 垂线快照.空).sync(垂线快照.CODEC).build());
    public static final Supplier<AttachmentType<环绕线组>> 环绕显现 =
            TYPES.register("thread_coil", () -> AttachmentType.builder(() -> 环绕线组.空).sync(环绕线组.CODEC).build());
    // 保留已发布的存档键，旧角色无需转换数据。
    public static final Supplier<AttachmentType<修习记录>> 心之种修习 =
            TYPES.register("heart_adaptation", () -> AttachmentType.builder(() -> 修习记录.空)
                    .serialize(修习记录.编码).copyOnDeath()
                    .sync((主体,接收人) -> 主体 == 接收人,ByteBufCodecs.fromCodec(修习记录.编码)).build());
    public static final Supplier<AttachmentType<灵思状态>> 灵思 =
            TYPES.register("meditation", () -> AttachmentType.builder(主体 -> new 灵思状态((net.minecraft.server.level.ServerPlayer) 主体)).build());
    public static final Supplier<AttachmentType<心之种成长>> 成长结算 =
            TYPES.register("heart_adaptation_pending", () -> AttachmentType.builder(心之种成长::new).build());
    public static final Supplier<AttachmentType<能量掌控>> 心之种掌控 =
            TYPES.register("heart_control", () -> AttachmentType.builder(() -> 能量掌控.默认)
                    .serialize(能量掌控.CODEC).copyOnDeath()
                    .sync((holder,recipient) -> holder == recipient,ByteBufCodecs.fromCodec(能量掌控.CODEC)).build());
    public static final Supplier<AttachmentType<能量掌控>> 掌控试用 =
            TYPES.register("heart_control_preview", () -> AttachmentType.builder(() -> 能量掌控.默认)
                    .sync((holder,recipient) -> holder == recipient,ByteBufCodecs.fromCodec(能量掌控.CODEC)).build());
    public static final Supplier<AttachmentType<丝线开发>> 丝线开发记录 =
            TYPES.register("thread_designs", () -> AttachmentType.builder(() -> 丝线开发.空)
                    .serialize(丝线开发.CODEC).copyOnDeath()
                    .sync((holder,recipient) -> holder == recipient,ByteBufCodecs.fromCodec(丝线开发.CODEC)).build());
    public static final Supplier<AttachmentType<线组快照>> 丝线显现 =
            TYPES.register("thread_visual", () -> AttachmentType.builder(() -> 线组快照.准备)
                    .sync(线组快照.CODEC).build());
    public static final Supplier<AttachmentType<魔力底色>> 个人魔力色 =
            TYPES.register("mana_tint", () -> AttachmentType.builder(() -> 魔力底色.默认)
                    .serialize(魔力底色.编码).copyOnDeath()
                    .sync(ByteBufCodecs.VAR_INT.map(魔力底色::new,魔力底色::值)).build());

    private static <T> Supplier<AttachmentType<技能作品集<T>>> 个人作品(String 名称,Supplier<玩家方案库<T>> 库) {
        return TYPES.register(名称, () -> {
            var 方案=库.get();
            return AttachmentType.builder(() -> 方案.空).serialize(方案.编码).copyOnDeath()
                    .sync((主体, 接收人) -> 主体 == 接收人, ByteBufCodecs.fromCodec(方案.编码)).build();
        });
    }
    public static final Supplier<AttachmentType<技能作品集<强化分配>>> 强化作品记录 =
            个人作品("enhancement_designs",()->强化方案.方案库);
    public static final Supplier<AttachmentType<技能作品集<放出阵列>>> 放出作品记录 =
            个人作品("burst_designs",()->魔力放出器.方案库);

    // 仅镜像正在生效的强化强度。交给追踪同步处理初见与离场，不保存到玩家存档。
    public static final Supplier<AttachmentType<强化状态>> 强化显现 =
            TYPES.register("enhancement_visual", () -> AttachmentType.builder(() -> 强化状态.关闭).sync(强化状态.编码).build());
    public static final Supplier<AttachmentType<试样册>> 空间作品 =
            TYPES.register("mana_sketches", () -> AttachmentType.builder(试样册::new)
                    .serialize(试样册.编码).copyOnDeath().build());
    public static final Supplier<AttachmentType<试样册.目录>> 空间目录 =
            TYPES.register("mana_sketch_page", () -> AttachmentType.builder(() -> 试样册.目录.空)
                    .sync((主体,接收人) -> 主体 == 接收人,试样册.目录.传输).build());
    public static final Supplier<AttachmentType<技能作品集<魔力构思>>> 魔力作品记录 =
            TYPES.register("mana_designs", () -> AttachmentType.builder(() -> 魔力作品.空)
                    .serialize(魔力作品.编码).copyOnDeath()
                    .sync((主体, 接收人) -> 主体 == 接收人, ByteBufCodecs.fromCodec(魔力作品.编码)).build());
    public static final Supplier<AttachmentType<java.util.Optional<塑造过程>>> 临场塑造 =
            TYPES.register("mana_sculpting", () -> AttachmentType.<java.util.Optional<塑造过程>>builder(() -> java.util.Optional.empty()).build());
    public static final Supplier<AttachmentType<雾群快照>> 魔力显现 =
            TYPES.register("world_mana", () -> AttachmentType.builder(() -> 雾群快照.空).sync(雾群快照.同步).build());
    public static final Supplier<AttachmentType<受约束区域>> 受场约束 =
            TYPES.register("active_guides", () -> AttachmentType.builder(() -> 受约束区域.空)
                    .sync((主体,接收人) -> 主体 == 接收人,受约束区域.编码).build());
    public static final Supplier<AttachmentType<魔力试样>> 空间试样 =
            TYPES.register("mana_studio", () -> AttachmentType.builder(魔力试样::空).sync(魔力试样.编码).build());
    public static final Supplier<AttachmentType<飞行调配>> 飞行偏好 =
            TYPES.register("flight_preference", () -> AttachmentType.builder(() -> 飞行调配.默认)
                    .serialize(飞行调配.存档).copyOnDeath()
                    .sync((主体, 接收人) -> 主体 == 接收人, ByteBufCodecs.fromCodec(飞行调配.编码)).build());
    public static final Supplier<AttachmentType<飞行供给>> 飞行动力 =
            TYPES.register("flight_drive", () -> AttachmentType.builder(飞行供给::读取)
                    .sync(飞行供给.编码).build());
    public static final Supplier<AttachmentType<撞击场>> 外力撞击 =
            TYPES.register("impact_field", () -> AttachmentType.builder(撞击场::new).build());
    public static final Supplier<AttachmentType<java.util.Map<java.util.UUID,net.minecraft.world.entity.player.Player>>> 远处造物 =
            TYPES.register("remote_constructs", () -> AttachmentType.<java.util.Map<java.util.UUID,net.minecraft.world.entity.player.Player>>builder(() -> new java.util.HashMap<>()).build());

    public static final Supplier<AttachmentType<魔力场>> 世界魔力 =
            TYPES.register("mana_field", () -> AttachmentType.builder(魔力场::new).build());
    public static final Supplier<AttachmentType<资源观测.会话表>> 观测窗口 =
            TYPES.register("resource_observation", () -> AttachmentType.builder(资源观测.会话表::new).build());
    public static final Supplier<AttachmentType<出力分配>> 出力分配表 =
            TYPES.register("output_allocations", () -> AttachmentType.builder(出力分配::new).build());
    public static final Supplier<AttachmentType<资源池能力>> 资源池能力 =
            TYPES.register("resource_pool", () -> AttachmentType.serializable(资源池能力::new).build());
}
