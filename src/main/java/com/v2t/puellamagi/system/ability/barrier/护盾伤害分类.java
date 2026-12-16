// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/barrier/护盾伤害分类.java

package com.v2t.puellamagi.system.ability.barrier;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;

import java.util.Set;

/**
 * 护盾伤害分类 —— 判定一次伤害<b>该不该被力场拦下</b>
 *
 * <h2>唯一判据：这份伤害来自壳外，还是来自壳内</h2>
 * 力场是包在身体外面的一层壳。它能挡住<b>穿过壳打进来</b>的东西，
 * 但对<b>已经在壳内发生</b>的事无能为力：
 * <ul>
 *     <li><b>壳外（拦）</b>：怪物挥击、投射物、爆炸、踩进火里、泡在岩浆里、喷溅药水……
 *         这些都要先跨过球面才能作用到人身上，故力场有机会顶住。</li>
 *     <li><b>壳内（不拦）</b>：身上已经着着的火每 tick 的烧伤、已经中了的毒与凋零、
 *         饥饿、窒息、冻伤……伤害源就在身体上（或身体自己的状态里），
 *         球面拦不到任何东西——挡在外面的壳不可能把已经烧在身上的火扑掉。</li>
 * </ul>
 *
 * <h2>由此推出的连锁结论</h2>
 * 既然踩进火里那一下被拦住了，玩家<b>就不该着火</b>——起始效果没能生效，
 * 后续的持续伤害压根不该存在。故护盾除了拦伤害，还要在生效期间
 * <b>阻止点燃与阻止新的有害效果附加</b>（见 {@code 战斗事件} 的对应处理）。
 * 这不是额外加的功能，而是"拦住了起因"这件事的必然推论。
 *
 * <p>反过来，<b>开盾之前</b>就已经着火/中毒的，护盾不负责清除：那是已经发生的事，
 * 开一层壳不能倒回去。于是"先中毒后开盾"与"开盾后被泼药水"表现不同，
 * 而这正是符合直觉的——玩家能理解"盾挡住了新的一瓶，但挡不掉已经在血里的毒"。</p>
 *
 * <h2>为什么用"白名单式的自身状态表"而不是反过来</h2>
 * 默认拦、只有明确列出的自身状态才放行。因为伤害类型是<b>开放集合</b>
 * （任何 mod 都能加），而绝大多数新增类型都是"外部打进来的东西"——
 * 默认拦对未知类型的猜测正确率远高。若反过来默认放行，装个武器 mod
 * 就会出现"这把剑的伤害护盾完全不管"的怪事，且很难察觉。
 *
 * <p>代价是 mod 自定义的持续伤害（某种自定义中毒）会被误拦。这类情况可以通过
 * 在这里补一条、或将来加配置项解决，而不是把整个判据反过来。</p>
 */
public final class 护盾伤害分类 {

    private 护盾伤害分类() {}

    /**
     * 「源自自身状态」的伤害类型：护盾对它们<b>完全不介入</b>。
     *
     * <p>共同点是<b>伤害源已经在壳内</b>——要么附着在身体上（燃烧、毒、凋零），
     * 要么是身体自身的处境（饥饿、窒息、憋气、冻伤），要么根本不是"被什么打到"
     * （虚空、指令击杀）。挡在外面的球面对它们无从发力。</p>
     */
    private static final Set<ResourceKey<DamageType>> 自身状态伤害 = Set.of(
            // —— 附着在身上的状态每 tick 的伤害 ——
            DamageTypes.ON_FIRE,      // 已经着火了（注意：IN_FIRE/LAVA 是"踩进去"，属壳外，要拦）
            DamageTypes.MAGIC,        // 毒、瞬间伤害等效果伤害
            DamageTypes.WITHER,       // 凋零
            DamageTypes.FREEZE,       // 冻伤（已经冻上了）

            // —— 身体自身的处境 ——
            DamageTypes.STARVE,       // 饥饿
            DamageTypes.DROWN,        // 溺水（憋不住气，不是"水打了你"）
            DamageTypes.DRY_OUT,      // 缺水（美西螈/鱼离水）
            DamageTypes.IN_WALL,      // 卡在方块里窒息——盾在体外，救不了体内
            DamageTypes.CRAMMING,     // 实体挤压

            // —— 不属于"被打到"的范畴，护盾无从拦截 ——
            DamageTypes.FELL_OUT_OF_WORLD,
            DamageTypes.GENERIC_KILL
    );

    /**
     * 本次伤害是否<b>源自自身状态</b>（护盾不介入）。
     *
     * @param 来源 伤害来源；为 null 时按"外部"处理（保守：宁可拦，见类注释）
     */
    public static boolean 是否源自自身状态(DamageSource 来源) {
        if (来源 == null) {
            return false;
        }
        // 有攻击者/直接实体 → 必然是外部打进来的，无需再查类型表。
        // 先判这一条能避开"某个 mod 用 MAGIC 类型做了一个法术攻击"的误判：
        // 那种伤害有施法者，理应被拦。
        if (来源.getEntity() != null ||来源.getDirectEntity() != null) {
            return false;
        }
        return 自身状态伤害.contains(来源.typeHolder().unwrapKey().orElse(null));
    }

    /**
     * 本次伤害是否<b>该被护盾拦截</b>（即来自壳外）。
     *
     * <p>与 {@link #是否源自自身状态} 互为反面。两个方向都提供是为了让调用处
     * 能写成正向判断而不必到处取反——取反的条件在阅读时格外容易看错。</p>
     */
    public static boolean 护盾应拦截(DamageSource 来源) {
        return !是否源自自身状态(来源);
    }
}
