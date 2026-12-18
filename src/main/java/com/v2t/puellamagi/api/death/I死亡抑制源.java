package com.v2t.puellamagi.api.death;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 死亡抑制源 —— 「这个玩家此刻不该死」的一条理由
 *
 * <h3>为什么需要这层抽象</h3>
 * <p>"血归零但不许死"在本 mod 里已经出现<b>多个互不相干的成因</b>：灵魂宝石空血假死、
 * 命运即将回滚（预知录制期受致命伤）……未来还会有别的（无敌帧类技能、剧情保护等）。
 * 而"不许死"这件事的<b>落地手段是固定的三处</b>（见 {@code 死亡抑制管理器} 说明）。</p>
 *
 * <p>若每个成因各自去 Mixin 那三处，就会出现 N 份重复的拦截代码，且彼此不知道对方存在
 * （一个说该死一个说不该死时行为取决于 Mixin 顺序）。故这里把成因抽成"源"：
 * 新增一个成因 = 实现本接口 + 注册一行，三处拦截代码一行不改。</p>
 *
 * <h3>只在服务端判定</h3>
 * <p>判定依据（能力、阶段、血量、标记）都是服务端权威数据，客户端没有也不该有。
 * 客户端需要的只是"结论"，由 {@code 死亡抑制管理器} 同步一个布尔过去，
 * 故本接口只接收 {@link ServerPlayer}。</p>
 */
public interface I死亡抑制源 {

    /**
     * 本源的唯一标识（用于去重注册与日志）
     */
    ResourceLocation 获取ID();

    /**
     * 此刻是否要抑制该玩家的死亡
     *
     * <p><b>实现约定</b>：不得调用 {@code isDeadOrDying()}（它本身就是被抑制的对象，
     * 会造成无限递归）。判血量请直接用 {@code getHealth()}。</p>
     *
     * @param 玩家 服务端玩家
     * @return true = 这个玩家现在不该死
     */
    boolean 是否抑制死亡(ServerPlayer 玩家);

    /** 生命另有所系时，失去肉体部位本身不等于耗尽生命。一次性保命仍走原死亡流程。 */
    default boolean 生命独立于身体(ServerPlayer 玩家) { return false; }

    /** 命中穿透到内层身体时返回该层的实际生命，空值表示只损伤当前层。 */
    default java.util.OptionalDouble 受击本体生命(ServerPlayer 玩家,net.minecraft.world.damagesource.DamageSource source) {
        return java.util.OptionalDouble.empty();
    }

    /** 命中时仍属活体的组织基点。外部生命载体无需与肉体在同一位置。 */
    default net.minecraft.world.phys.Vec3 重构基点(ServerPlayer 玩家) {
        return 玩家.getEyePosition();
    }

    /** 仅当关键组织首次断开且存活时解析。没有可用的体外落点则保持原地修复。 */
    default java.util.Optional<net.minecraft.world.phys.Vec3> 体外重构位置(ServerPlayer 玩家) {
        return java.util.Optional.empty();
    }
}
