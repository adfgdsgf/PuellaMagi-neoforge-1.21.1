// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/灾厄伤害归属.java

package com.v2t.puellamagi.system.ability.calamity;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;

import java.util.UUID;

/**
 * 灾厄伤害归属（判定"本次伤害的灾厄归属使用者是谁"）
 *
 * <h2>解决什么</h2>
 * 易损放大需要知道"这一下伤害，是不是某个曾标记该目标的使用者（或其下属）打的"。但伤害来源有两类，
 * 取归属的方式不同，本类统一收口：
 * <ul>
 *     <li><b>玩家/下属直接造成</b>（拿武器、宠物撕咬）：从 {@link DamageSource#getEntity()} 拿到攻击者，
 *         若是<b>下属</b>（实现 {@link OwnableEntity} 的宠物/召唤物，含多数 mod 单位）则<b>追溯其主人链</b>，
 *         最终归属到根主人——实现"下属即主人出手"。</li>
 *     <li><b>灾厄事件造成</b>（铁砧砸、雷劈）：伤害源是环境（fallingBlock/lightningBolt），attacker 为 null，
 *         无法从来源追溯使用者。故灾厄事件施加伤害时用 {@link #以使用者施加} 包裹，把"本次代表哪个使用者"
 *         临时标注在调用上下文里；本类解析时<b>优先读这个标注</b>。</li>
 * </ul>
 *
 * <h2>为什么用调用上下文而非给伤害源塞数据</h2>
 * 灾厄事件的 {@code hurt} 与它触发的 {@code LivingHurtEvent} 在<b>同一线程同一调用栈同步</b>完成，
 * 故用 ThreadLocal 标注"当前正在施加的灾厄伤害属于谁"，事件处理器同步读取、施加完即清除，
 * 不污染伤害源类型（盔甲/抗性/死亡信息仍按原版环境伤害走），内聚且无副作用。
 *
 * <p>纯静态工具，无状态（ThreadLocal 仅作"本次施加"的瞬时传递，用完即清）。</p>
 */
public final class 灾厄伤害归属 {

    private 灾厄伤害归属() {}

    /** 追溯主人链的防环上限（防御异常的循环拥有关系） */
    private static final int 追溯上限 = 16;

    /** 当前正在施加的灾厄伤害的"归属使用者"标注（同线程同步施加期间有效，用完清除） */
    private static final ThreadLocal<UUID> 当前灾厄来源 = new ThreadLocal<>();

    // ==================== 灾厄事件施加伤害时的包裹 ====================

    /**
     * 以某使用者的身份施加一次伤害：在施加期间标注"本次伤害归属该使用者"，
     * 供随后同步触发的受伤事件识别（用于易损放大判定）。
     *
     * <p>灾厄事件（铁砧/落雷等）调用 {@code 目标.hurt(...)} 时应包在本方法内，
     * 这样即使伤害源是环境类型，也能被认作"该使用者通过灾厄造成"。</p>
     *
     * @param 使用者UUID 本次灾厄伤害的归属使用者（来源使用者本人）
     * @param 施加动作   实际的 hurt 调用
     */
    public static void 以使用者施加(UUID 使用者UUID, Runnable 施加动作) {
        UUID 旧值 = 当前灾厄来源.get();
        当前灾厄来源.set(使用者UUID);
        try {
            施加动作.run();
        } finally {
            // 还原而非直接清除：支持嵌套（理论上不会，但稳妥）
            if (旧值 == null) {
                当前灾厄来源.remove();
            } else {
                当前灾厄来源.set(旧值);
            }
        }
    }

    // ==================== 归属解析 ====================

    /**
     * 解析本次伤害的"灾厄归属使用者"UUID
     *
     * <p>优先级：① 调用上下文标注（灾厄事件路径）② 攻击者及其主人链追溯（玩家/下属路径）。
     * 都拿不到返回 {@code null}（如纯环境摔落/火，无归属使用者）。</p>
     *
     * @param source 伤害来源
     * @return 归属使用者 UUID；无法归属返回 null
     */
    public static UUID 解析归属使用者(DamageSource source) {
        // ① 灾厄事件标注优先
        UUID 标注 = 当前灾厄来源.get();
        if (标注 != null) return 标注;

        // ② 攻击者 → 追溯根主人
        if (source == null) return null;
        return 追溯根主人(source.getEntity());
    }

    /**
     * 从攻击者沿"主人链"追溯到根：实体本身有 UUID 即为候选，若它是下属（{@link OwnableEntity}）
     * 且有主人 UUID，则归属上移到主人。循环到非下属或主人缺失为止。
     *
     * @return 根归属 UUID；传入 null 返回 null
     */
    private static UUID 追溯根主人(Entity 攻击者) {
        Entity 当前 = 攻击者;
        UUID 归属 = (当前 == null) ? null : 当前.getUUID();

        int 防护 = 0;
        while (当前 instanceof OwnableEntity 下属 && 防护++ < 追溯上限) {
            UUID 主人UUID = 下属.getOwnerUUID();
            if (主人UUID == null) break;       // 无主（如野生）→ 归属停在当前实体
            归属 = 主人UUID;                    // 归属上移到主人
            Entity 主人 = 下属.getOwner();      // 取主人实体，看是否还是下属（嵌套拥有）
            if (主人 == null) break;            // 主人不在场 → 用其 UUID 作归属即可
            当前 = 主人;
        }
        return 归属;
    }
}
