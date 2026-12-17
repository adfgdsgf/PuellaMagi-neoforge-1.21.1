// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/灾厄免疫.java

package com.v2t.puellamagi.system.ability.calamity;

import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 灾厄免疫（免疫判定的单一卡点）
 *
 * <h2>规则</h2>
 * <b>能完整使用灾厄能力的玩家，永远不受灾厄及其衍生影响</b>（与是否变身无关）。
 * 预留占位："有权限但满足某条件 → 解除免疫/部分免疫"。
 *
 * <h2>为什么是单一卡点（禁止散落硬编码）</h2>
 * 免疫绝不能写进每个灾厄事件里（10 个事件写 10 遍 = 硬编码地狱，且新增灾厄必漏判）。
 * 所有发作入口——{@link 灾厄调度器} 的主动发作、未来 AOE 反噬等被动发作——都在发作前
 * 统一调用 {@link #是否免疫}，免疫规则只此一处。新增灾厄无需关心免疫，天然继承。
 *
 * <h2>判据来源（与变身解耦）</h2>
 * 主判据走<b>契约持久数据</b>：{@link 契约管理器#获取类型} → 固有能力ID 是否等于灾厄能力ID。
 * 契约是持久的（随存档），<b>不依赖玩家当前是否变身</b>，正好满足"能完整使用即免疫"。
 * 这套判据与 {@code 时停豁免系统} 判断"是否拥有时停能力"完全同源。
 *
 * <h2>为什么不能只靠契约类型（预留"复制"类）</h2>
 * 未来可能出现"复制"这类能力——其契约固有能力并非"灾厄"，却能动态获得灾厄能力。
 * 此时按契约类型查不到"灾厄"，但她实际能用，理应同样免疫。因此判定收口成单一私有方法
 * {@link #是否拥有灾厄能力权限}，内部除契约主判据外预留"动态能力来源"接入点：待"能力归属/
 * 复制"系统建立后，只在该方法内补一条判断，所有发作入口与免疫调用方都无需改动。
 */
public final class 灾厄免疫 {

    private 灾厄免疫() {}

    /** 灾厄能力ID，与 {@link 灾厄能力} 的注册ID保持一致 */
    private static final ResourceLocation 灾厄能力ID = 资源工具.本mod("calamity");

    /**
     * 该实体当前是否免疫灾厄（所有发作入口的统一前置检查）
     *
     * @param 目标 任意受灾厄影响的生物
     * @return true 表示免疫，调用方应整条跳过本次发作
     */
    public static boolean 是否免疫(LivingEntity 目标) {
        if (目标 == null) return false;

        // 非玩家实体不可能拥有灾厄能力权限 → 永不免疫（怪物/动物照常倒霉）
        if (!(目标 instanceof Player player)) return false;

        // 无灾厄能力权限 → 不免疫
        if (!是否拥有灾厄能力权限(player)) return false;

        // 有权限，但满足"解除免疫"的特殊条件 → 不免疫（占位，当前恒不触发）
        if (是否被解除免疫(player)) return false;

        // 有权限且未被解除 → 免疫
        return true;
    }

    /**
     * 是否拥有"完整使用灾厄能力"的权限（免疫的根本判据 · 与变身无关）
     *
     * <p>当前实现：契约固有能力ID == 灾厄能力ID（持久判据）。</p>
     *
     * <p><b>未来接入点（"复制"类等动态获得灾厄能力的情形）</b>：在此追加一条
     * "动态能力来源"判断即可，例如（伪代码，待能力归属系统建立后实现）：</p>
     * <pre>
     *   if (能力归属.是否拥有(player, 灾厄能力ID)) return true;
     * </pre>
     * <p>届时仅改本方法一处，{@link #是否免疫} 及所有调用方无需变动。</p>
     */
    private static boolean 是否拥有灾厄能力权限(Player player) {
        return 契约管理器.获取类型(player)
                .map(type -> type.获取固有能力ID())
                .map(灾厄能力ID::equals)
                .orElse(false);
    }

    /**
     * 是否"有权限但满足某条件 → 不免疫/部分免疫"（占位）
     *
     * <p>设计文档 §⑩ 预留的"有权限但满足某条件则不免疫"接入点。当前恒返回 false
     * （即有权限就完全免疫）。未来若加入"被特定状态压制时丧失免疫"等规则，只改本方法。</p>
     */
    private static boolean 是否被解除免疫(Player player) {
        // 占位：当前无任何解除免疫的条件
        return false;
    }
}
